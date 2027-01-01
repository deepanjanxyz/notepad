package com.deepanjanxyz.notepad.desktop.sync

import com.deepanjanxyz.notepad.desktop.data.DesktopJsonCodec
import com.deepanjanxyz.notepad.domain.model.Note
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Mirror of EliteMemoProAPI's `WebNoteSummaryDto` / `WebNoteDetailDto`
 * exchanged over the companion app's local HTTPS/HTTP server.
 */
data class RemoteNoteSnapshot(
    val id: String,
    val title: String,
    val content: String,
    val updatedAt: Long,
    val colorIndex: Int,
    val pinned: Boolean,
    val archived: Boolean,
    val tags: List<String>
)

/**
 * Decides which device must present the conflict confirmation popup.
 * Per product rule: whichever app holds the MOST up-to-date data displays
 * the popup before overwriting the older side.
 */
enum class ConflictPopupOwner {
    SHOW_ON_DESKTOP,
    SHOW_ON_COMPANION
}

data class NoteSyncConflict(
    val localNote: Note,
    val remoteNote: RemoteNoteSnapshot,
    val popupOwner: ConflictPopupOwner
)

data class SyncPlan(
    val toImportLocally: List<RemoteNoteSnapshot>,
    val toPushToCompanion: List<Note>,
    val conflictsForDesktopPopup: List<NoteSyncConflict>,
    val conflictsDeferredToCompanion: List<NoteSyncConflict>
)

sealed interface CompanionSyncResult {
    data class Connected(val endpoint: String, val plan: SyncPlan, val remoteCount: Int) : CompanionSyncResult
    data class Failed(val endpoint: String, val reason: String) : CompanionSyncResult
}

object CompanionSyncEngine {

    /**
     * Pure business logic comparing local notes against companion snapshots.
     * Matches notes by title (case-insensitive) when numeric IDs are not aligned.
     */
    fun computeSyncPlan(
        localNotes: List<Note>,
        remoteNotes: List<RemoteNoteSnapshot>
    ): SyncPlan {
        val activeLocal = localNotes.filterNot { it.inTrash }
        val localByKey = activeLocal.associateBy { normalizeKey(it.title, it.id.toString()) }
        val remoteByKey = remoteNotes.associateBy { normalizeKey(it.title, it.id) }

        val toImport = mutableListOf<RemoteNoteSnapshot>()
        val toPush = mutableListOf<Note>()
        val desktopPopups = mutableListOf<NoteSyncConflict>()
        val companionPopups = mutableListOf<NoteSyncConflict>()

        for ((key, remote) in remoteByKey) {
            val local = localByKey[key]
            if (local == null) {
                toImport.add(remote)
                continue
            }
            if (local.content.trim() == remote.content.trim() && local.isPinned == remote.pinned) {
                continue
            }
            val owner = if (local.updatedAt >= remote.updatedAt) {
                ConflictPopupOwner.SHOW_ON_DESKTOP
            } else {
                ConflictPopupOwner.SHOW_ON_COMPANION
            }
            val conflict = NoteSyncConflict(localNote = local, remoteNote = remote, popupOwner = owner)
            if (owner == ConflictPopupOwner.SHOW_ON_DESKTOP) {
                desktopPopups.add(conflict)
            } else {
                companionPopups.add(conflict)
            }
        }

        for ((key, local) in localByKey) {
            if (key !in remoteByKey) {
                toPush.add(local)
            }
        }

        return SyncPlan(
            toImportLocally = toImport,
            toPushToCompanion = toPush,
            conflictsForDesktopPopup = desktopPopups,
            conflictsDeferredToCompanion = companionPopups
        )
    }

    suspend fun fetchAndPlanSync(
        baseUrl: String,
        localNotes: List<Note>,
        authToken: String = ""
    ): CompanionSyncResult = withContext(Dispatchers.IO) {
        val normalized = baseUrl.trim().trimEnd('/')
        if (normalized.isBlank()) {
            return@withContext CompanionSyncResult.Failed(baseUrl, "Companion URL is empty")
        }
        val client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build()

        runCatching {
            val listReq = HttpRequest.newBuilder()
                .uri(URI.create("$normalized/api/notes"))
                .timeout(Duration.ofSeconds(6))
                .apply {
                    if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
                }
                .GET()
                .build()

            val listResp = client.send(listReq, HttpResponse.BodyHandlers.ofString())
            if (listResp.statusCode() !in 200..299) {
                return@withContext CompanionSyncResult.Failed(
                    normalized,
                    "Companion returned HTTP ${listResp.statusCode()}"
                )
            }
            val remoteNotes = parseRemoteNotes(listResp.body()).map { summary ->
                fetchNoteDetailOrFallback(client, normalized, authToken, summary)
            }
            val plan = computeSyncPlan(localNotes, remoteNotes)
            CompanionSyncResult.Connected(
                endpoint = normalized,
                plan = plan,
                remoteCount = remoteNotes.size
            )
        }.getOrElse { error ->
            CompanionSyncResult.Failed(normalized, error.message ?: "Unable to reach companion")
        }
    }

    @Suppress("UNCHECKED_CAST")
    internal fun parseRemoteNotes(body: String): List<RemoteNoteSnapshot> {
        val root = DesktopJsonCodec.parseObject(body) ?: return emptyList()
        val items = root["notes"] as? List<Any?> ?: return emptyList()
        return items.mapNotNull { entry ->
            val m = entry as? Map<String, Any?> ?: return@mapNotNull null
            val tagsRaw = m["tags"] as? String ?: ""
            RemoteNoteSnapshot(
                id = m["id"] as? String ?: return@mapNotNull null,
                title = m["title"] as? String ?: "",
                content = m["preview"] as? String ?: "",
                updatedAt = (m["updatedAt"] as? Number)?.toLong() ?: 0L,
                colorIndex = (m["colorIndex"] as? Number)?.toInt() ?: 0,
                pinned = m["pinned"] as? Boolean ?: false,
                archived = m["archived"] as? Boolean ?: false,
                tags = tagsRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }
            )
        }
    }

    private fun fetchNoteDetailOrFallback(
        client: HttpClient,
        baseUrl: String,
        authToken: String,
        summary: RemoteNoteSnapshot
    ): RemoteNoteSnapshot {
        val encodedId = URLEncoder.encode(summary.id, Charsets.UTF_8)
        val req = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl/api/note?id=$encodedId"))
            .timeout(Duration.ofSeconds(4))
            .apply {
                if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
            }
            .GET()
            .build()
        val resp = runCatching { client.send(req, HttpResponse.BodyHandlers.ofString()) }.getOrNull()
        if (resp == null || resp.statusCode() !in 200..299) return summary
        val detail = DesktopJsonCodec.parseObject(resp.body()) ?: return summary
        return summary.copy(
            content = detail["content"] as? String ?: summary.content,
            title = detail["title"] as? String ?: summary.title
        )
    }

    private fun normalizeKey(title: String, fallbackId: String): String =
        title.trim().lowercase().ifBlank { "id:$fallbackId" }
}

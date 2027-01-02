package com.deepanjanxyz.notepad.desktop.sync

import com.deepanjanxyz.notepad.desktop.data.DesktopJsonCodec
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.security.CompanionSyncConfig
import com.deepanjanxyz.notepad.domain.security.SharedEncryptedBackup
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

data class DiscoveredPeer(
    val id: String,
    val name: String,
    val endpoint: String,
    val isLocked: Boolean = true
)

sealed interface CompanionSyncResult {
    data class Connected(val endpoint: String, val plan: SyncPlan, val remoteCount: Int) : CompanionSyncResult
    data class Failed(val endpoint: String, val reason: String) : CompanionSyncResult
}

object CompanionSyncEngine {

    /** Encrypts a sync payload using the shared EMPENC01 envelope format. */
    fun encryptSyncPayload(plaintextJson: String, password: String): ByteArray =
        SharedEncryptedBackup.encrypt(plaintextJson, password)

    /** Decrypts an EMPENC01 sync payload received from another device. */
    fun decryptSyncPayload(bytes: ByteArray, password: String): SharedEncryptedBackup.ReadResult =
        SharedEncryptedBackup.decrypt(bytes, password)

    /** Probes a candidate LAN endpoint's `/api/health` to discover available companions/peers. */
    suspend fun discoverLocalCompanions(preferredEndpoint: String): List<DiscoveredPeer> =
        withContext(Dispatchers.IO) {
            val candidates = listOf(
                preferredEndpoint.trim().trimEnd('/'),
                "https://127.0.0.1:8443",
                "http://127.0.0.1:8080"
            ).filter { it.isNotBlank() }.distinct()
            val client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(1))
                .build()
            candidates.mapNotNull { url ->
                runCatching {
                    val req = HttpRequest.newBuilder()
                        .uri(URI.create("$url/api/health"))
                        .timeout(Duration.ofSeconds(1))
                        .GET()
                        .build()
                    val resp = client.send(req, HttpResponse.BodyHandlers.ofString())
                    if (resp.statusCode() in 200..299) {
                        val obj = DesktopJsonCodec.parseObject(resp.body())
                        val peerName = (obj?.get("deviceName") as? String)
                            ?: (obj?.get("service") as? String)
                            ?: "EliteMemoProAPI Companion"
                        DiscoveredPeer(
                            id = url,
                            name = peerName,
                            endpoint = url,
                            isLocked = true
                        )
                    } else null
                }.getOrNull()
            }
        }

    /** Verifies an entered pairing password against the stored non-reversible PBKDF2 proof. */
    fun verifyPairingPassword(password: String, config: CompanionSyncConfig): Boolean =
        SharedEncryptedBackup.verifyPasswordProof(
            password = password,
            saltHex = config.passwordSaltHex,
            proofHex = config.passwordProofHex
        )

    /**
     * Builds a preserved duplicate note when the user chooses `KEEP_BOTH`
     * in the conflict resolution popup.
     */
    fun buildConflictCopyNote(
        conflict: NoteSyncConflict,
        now: Long = System.currentTimeMillis()
    ): Note {
        val baseTitle = conflict.remoteNote.title.ifBlank { conflict.localNote.title.ifBlank { "Untitled" } }
        return conflict.localNote.copy(
            id = 0L,
            title = "$baseTitle (Conflict copy)",
            content = conflict.remoteNote.content,
            colorIndex = conflict.remoteNote.colorIndex,
            isPinned = false,
            tags = (conflict.localNote.tags + conflict.remoteNote.tags).distinct(),
            createdAt = now,
            updatedAt = now
        )
    }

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
        authToken: String = "",
        syncPassword: String = ""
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
                    if (syncPassword.isNotBlank()) header("X-EliteMemo-Encrypted", "EMPENC01")
                }
                .GET()
                .build()

            val listResp = client.send(listReq, HttpResponse.BodyHandlers.ofByteArray())
            if (listResp.statusCode() !in 200..299) {
                return@withContext CompanionSyncResult.Failed(
                    normalized,
                    "Companion returned HTTP ${listResp.statusCode()}"
                )
            }
            val rawBytes = listResp.body()
            val decodedBody = if (SharedEncryptedBackup.isEncrypted(rawBytes)) {
                if (syncPassword.isBlank()) {
                    return@withContext CompanionSyncResult.Failed(
                        normalized,
                        "Companion payload is encrypted. Enter your sync password."
                    )
                }
                when (val decrypted = decryptSyncPayload(rawBytes, syncPassword)) {
                    is SharedEncryptedBackup.ReadResult.Success -> decrypted.json
                    SharedEncryptedBackup.ReadResult.WrongPassword ->
                        return@withContext CompanionSyncResult.Failed(normalized, "Wrong sync password")
                    else ->
                        return@withContext CompanionSyncResult.Failed(normalized, "Invalid encrypted sync payload")
                }
            } else {
                rawBytes.toString(Charsets.UTF_8)
            }

            val remoteNotes = parseRemoteNotes(decodedBody).map { summary ->
                fetchNoteDetailOrFallback(client, normalized, authToken, syncPassword, summary)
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
        syncPassword: String,
        summary: RemoteNoteSnapshot
    ): RemoteNoteSnapshot {
        val encodedId = URLEncoder.encode(summary.id, Charsets.UTF_8)
        val req = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl/api/note?id=$encodedId"))
            .timeout(Duration.ofSeconds(4))
            .apply {
                if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
                if (syncPassword.isNotBlank()) header("X-EliteMemo-Encrypted", "EMPENC01")
            }
            .GET()
            .build()
        val resp = runCatching { client.send(req, HttpResponse.BodyHandlers.ofByteArray()) }.getOrNull()
        if (resp == null || resp.statusCode() !in 200..299) return summary
        val raw = resp.body()
        val body = if (SharedEncryptedBackup.isEncrypted(raw)) {
            if (syncPassword.isBlank()) return summary
            (decryptSyncPayload(raw, syncPassword) as? SharedEncryptedBackup.ReadResult.Success)?.json ?: return summary
        } else {
            raw.toString(Charsets.UTF_8)
        }
        val detail = DesktopJsonCodec.parseObject(body) ?: return summary
        return summary.copy(
            content = detail["content"] as? String ?: summary.content,
            title = detail["title"] as? String ?: summary.title
        )
    }

    private fun normalizeKey(title: String, fallbackId: String): String =
        title.trim().lowercase().ifBlank { "id:$fallbackId" }
}

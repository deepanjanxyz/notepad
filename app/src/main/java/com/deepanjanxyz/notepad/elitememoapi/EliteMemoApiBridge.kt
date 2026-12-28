package com.deepanjanxyz.notepad.elitememoapi

import android.content.ComponentName
import android.content.Context
import com.deepanjanxyz.notepad.NotepadApplication
import com.deepanjanxyz.notepad.domain.repository.RetriedCreateConflictException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import com.deepanjanxyz.notepad.core.ipc.ICoreBridge
import com.deepanjanxyz.notepad.core.ipc.ICoreCallback
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** What a bridge call came back with. */
sealed interface BridgeResult {
    data class Response(
        val statusCode: Int,
        val headersJson: String,
        val body: ByteArray
    ) : BridgeResult

    data class InstallPrompted(val versionLabel: String) : BridgeResult

    data class Capability(val status: Int, val payloadJson: String) : BridgeResult

    data class Failure(val code: Int, val message: String) : BridgeResult
}

/**
 * A live update event streamed by the companion while it downloads and verifies a build.
 * Kept off [BridgeResult] so progress never resolves the install request.
 */
data class InstallProgress(
    val stage: String,
    val bytesRead: Long,
    val totalBytes: Long,
    val path: String
)

/**
 * Client for the Elite Memo Pro API companion app.
 *
 * Elite Memo Pro deliberately holds no permissions, so everything that needs the network or
 * the package installer is asked for over this signature-protected bound service. The service
 * refuses callers signed with a different certificate, and nothing here can widen that.
 */
private const val TAG = "EliteMemoApiBridge"
private const val MSG_NOT_CONNECTED = "Not connected."
private const val MSG_NO_SESSION = "No session."
private const val MSG_REQUEST_TIMEOUT = "The request timed out."
private const val MSG_DOWNLOAD_TIMEOUT = "The download timed out."
private const val MSG_WRITE_FAILED = "The write failed."
private const val MSG_NO_NOTE = "No note given."
private const val MSG_UNKNOWN_ACTION = "Unknown action."
private const val JSON_ERROR = "error"
private const val JSON_CONFLICT = "conflict"
private const val JSON_ID = "id"
private const val JSON_CONTENT = "content"
private const val JSON_COLOR_INDEX = "colorIndex"

class EliteMemoApiBridge(context: Context) {
    private val appContext = context.applicationContext
    private val pending = ConcurrentHashMap<String, CompletableDeferred<BridgeResult>>()
    private val installListeners =
        ConcurrentHashMap<String, (InstallProgress) -> Unit>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Called after a write lands in the database, so the browser can be refreshed. */
    var onNotesChanged: (() -> Unit)? = null
    private var service: ICoreBridge? = null
    private var sessionId: String? = null
    private var bound = false
    private var awaitingService: CompletableDeferred<ICoreBridge>? = null
    private val connectMutex = Mutex()

    private val callback = object : ICoreCallback.Stub() {
        override fun onNetworkResponse(
            requestId: String?,
            statusCode: Int,
            headersJson: String?,
            body: ByteArray?
        ) {
            complete(
                requestId,
                BridgeResult.Response(statusCode, headersJson.orEmpty(), body ?: ByteArray(0))
            )
        }

        override fun onInstallPrompted(requestId: String?, versionLabel: String?) {
            complete(requestId, BridgeResult.InstallPrompted(versionLabel.orEmpty()))
        }

        override fun onCapabilityResult(
            capability: String?,
            requestId: String?,
            status: Int,
            payloadJson: String?
        ) {
            if (capability == WRITE_CAPABILITY) {
                if (requestId != null) applyWrite(requestId, payloadJson)
                return
            }
            if (capability == INSTALL_STATE_CAPABILITY) {
                val listener = requestId?.let { installListeners[it] }
                listener?.invoke(parseInstallProgress(payloadJson))
                return
            }
            complete(requestId, BridgeResult.Capability(status, payloadJson.orEmpty()))
        }

        override fun onError(requestId: String?, errorCode: Int, message: String?) {
            complete(requestId, BridgeResult.Failure(errorCode, message.orEmpty()))
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val bridge = ICoreBridge.Stub.asInterface(binder)
            service = bridge
            awaitingService?.complete(bridge)
            awaitingService = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            sessionId = null
            // End every waiting call now instead of letting it sit until the timeout.
            pending.values.forEach { deferred ->
                deferred.complete(
                    BridgeResult.Failure(ERROR_UNAVAILABLE, "The companion disconnected.")
                )
            }
            pending.clear()
            installListeners.clear()
        }
    }

    /** Whether the companion package is installed at all. */
    fun isCompanionInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(COMPANION_PACKAGE, 0)
    }.isSuccess

    /** Whether a bound, verified session is currently open. */
    fun isConnected(): Boolean = service != null && sessionId != null

    /** Binds the service and opens a session. Returns true when a session is usable. */
    suspend fun connect(): Boolean = withContext(Dispatchers.IO) {
        // A refresh and a record tap can ask for a session at the same time. Without this
        // lock the second bind replaces the first waiter, times out, and unbinds the
        // session the first one just opened.
        connectMutex.withLock {
            if (service != null && sessionId != null) return@withContext true
            val deferred = CompletableDeferred<ICoreBridge>()
            awaitingService = deferred
            val boundNow = runCatching {
                appContext.bindService(
                    Intent(BIND_ACTION).setPackage(COMPANION_PACKAGE),
                    connection,
                    Context.BIND_AUTO_CREATE
                )
            }.getOrDefault(false)
            if (!boundNow) {
                awaitingService = null
                return@withContext false
            }
            bound = true
            val bridge = withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
            awaitingService = null
            if (bridge == null) {
                disconnect()
                return@withContext false
            }
            val opened = runCatching {
                bridge.connect(ICoreBridge.PROTOCOL_VERSION, callback)
            }.getOrNull()
            sessionId = opened
            opened != null
        }
    }

    /** Sends one HTTPS request through the companion and waits for its response. */
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): BridgeResult = withContext(Dispatchers.IO) {
        val bridge = service
            ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NOT_CONNECTED)
        val session = sessionId
            ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NO_SESSION)
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<BridgeResult>()
        pending[requestId] = deferred
        try {
            bridge.performNetworkRequest(
                session,
                requestId,
                method,
                url,
                headersToJson(headers),
                ByteArray(0)
            )
            withTimeoutOrNull(REQUEST_TIMEOUT_MS) { deferred.await() }
                ?: BridgeResult.Failure(ERROR_TIMEOUT, MSG_REQUEST_TIMEOUT)
        } catch (exception: RemoteException) {
            BridgeResult.Failure(ERROR_UNAVAILABLE, exception.message.orEmpty())
        } finally {
            pending.remove(requestId)
        }
    }

    /** Asks the companion to download a release and open the system installer. */
    suspend fun installRelease(
        apkUrl: String,
        versionLabel: String,
        onProgress: (InstallProgress) -> Unit = {}
    ): BridgeResult = withContext(Dispatchers.IO) {
        val bridge = service
            ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NOT_CONNECTED)
        val session = sessionId
            ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NO_SESSION)
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<BridgeResult>()
        pending[requestId] = deferred
        installListeners[requestId] = onProgress
        try {
            // runCatching keeps a failing binder call from escaping, without a catch
            // clause broad enough to swallow exceptions this code cannot name.
            runCatching { bridge.installRelease(session, requestId, apkUrl, versionLabel) }
                .onFailure { error ->
                    return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, error.message.orEmpty())
                }
            withTimeoutOrNull(INSTALL_TIMEOUT_MS) { deferred.await() }
                ?: BridgeResult.Failure(ERROR_TIMEOUT, MSG_DOWNLOAD_TIMEOUT)
        } finally {
            pending.remove(requestId)
            installListeners.remove(requestId)
        }
    }

    private fun parseInstallProgress(payloadJson: String?): InstallProgress {
        val body = runCatching { JSONObject(payloadJson.orEmpty()) }.getOrNull()
        return InstallProgress(
            stage = body?.optString("stage").orEmpty(),
            bytesRead = body?.optLong("bytes", 0L) ?: 0L,
            totalBytes = body?.optLong("total", -1L) ?: -1L,
            path = body?.optString("path").orEmpty()
        )
    }

    /**
     * An intent that opens the companion's capture screen purely to show a permission dialog.
     *
     * Android will only draw a runtime permission prompt for a visible activity, so the app -
     * which is in the foreground when the user taps record - starts the companion's exported
     * screen instead of asking a background service to do it. The screen checks that the caller
     * is Elite Memo Pro signed with the same certificate before it asks for anything.
     */
    fun permissionRequestIntent(permission: String): Intent =
        Intent()
            .setComponent(ComponentName(COMPANION_PACKAGE, MEDIA_PROMPT_ACTIVITY))
            .putExtra(MEDIA_EXTRA_REQUEST_ID, UUID.randomUUID().toString())
            .putExtra(MEDIA_EXTRA_KIND, MEDIA_KIND_PERMISSION)
            .putExtra(MEDIA_EXTRA_PERMISSION, permission)
            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

    /**
     * Launches the companion's translucent activity from the foreground to start the
     * microphone foreground service. Android 14+ blocks microphone capture when a
     * foreground service is started from a background bound service with no visible activity.
     */
    fun startAudioIntent(): Intent =
        Intent()
            .setComponent(ComponentName(COMPANION_PACKAGE, MEDIA_PROMPT_ACTIVITY))
            .putExtra(MEDIA_EXTRA_REQUEST_ID, UUID.randomUUID().toString())
            .putExtra(MEDIA_EXTRA_KIND, MEDIA_KIND_START_AUDIO)
            .putExtra(MEDIA_EXTRA_PERMISSION, android.Manifest.permission.RECORD_AUDIO)
            .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

    /** The capabilities this companion build offers, as a JSON array. */
    suspend fun capabilities(): String? = withContext(Dispatchers.IO) {
        val bridge = service ?: return@withContext null
        runCatching { bridge.getCapabilities() }.getOrNull()
    }

    /** Runs a capability on the companion and waits for its result. */
    suspend fun invoke(capability: String, payloadJson: String): BridgeResult =
        withContext(Dispatchers.IO) {
            val bridge = service
                ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NOT_CONNECTED)
            val session = sessionId
                ?: return@withContext BridgeResult.Failure(ERROR_UNAVAILABLE, MSG_NO_SESSION)
            val requestId = UUID.randomUUID().toString()
            val deferred = CompletableDeferred<BridgeResult>()
            pending[requestId] = deferred
            try {
                bridge.invoke(session, capability, requestId, payloadJson)
                withTimeoutOrNull(REQUEST_TIMEOUT_MS) { deferred.await() }
                    ?: BridgeResult.Failure(ERROR_TIMEOUT, MSG_REQUEST_TIMEOUT)
            } catch (exception: RemoteException) {
                BridgeResult.Failure(ERROR_UNAVAILABLE, exception.message.orEmpty())
            } finally {
                pending.remove(requestId)
            }
        }

    fun disconnect() {
        val bridge = service
        val session = sessionId
        if (bridge != null && session != null) {
            try {
                bridge.disconnect(session)
            } catch (exception: RemoteException) {
                Log.d(TAG, "The companion already dropped the session.", exception)
            }
        }
        sessionId = null
        service = null
        if (bound) {
            try {
                appContext.unbindService(connection)
            } catch (exception: IllegalArgumentException) {
                Log.d(TAG, "The service was already unbound.", exception)
            }
            bound = false
        }
    }

    /** Runs a write from the browser against the real database, then answers the companion. */
    private fun applyWrite(requestId: String, payloadJson: String?) {
        scope.launch {
            // runCatching keeps a failing write from taking the coroutine down, without
            // a catch clause broad enough to hide what actually went wrong.
            val reply = runCatching { applyWriteNow(JSONObject(payloadJson.orEmpty())) }
                .getOrElse { exception ->
                    if (exception is RetriedCreateConflictException) {
                        JSONObject()
                            .put(JSON_CONFLICT, true)
                            .put(JSON_ID, exception.noteId.toString())
                            .put(JSON_ERROR, exception.message ?: MSG_WRITE_FAILED)
                    } else {
                        JSONObject().put(JSON_ERROR, exception.message ?: MSG_WRITE_FAILED)
                    }
                }
            val bridge = service
            val session = sessionId
            if (bridge != null && session != null) {
                val envelope = JSONObject()
                    .put("requestId", requestId)
                    .put("body", reply.toString())
                // Leave the outer error unset on conflicts so the companion forwards the full body.
                if (reply.has(JSON_ERROR) && !reply.optBoolean(JSON_CONFLICT)) {
                    envelope.put(JSON_ERROR, reply.optString(JSON_ERROR))
                }
                runCatching {
                    bridge.invoke(session, WRITE_RESULT_CAPABILITY, requestId, envelope.toString())
                }.onFailure { exception ->
                    // The session ended before the reply could be sent.
                    Log.d(TAG, "The browser session closed before the write result was sent.", exception)
                }
            }
            if (!payloadJson.orEmpty().contains("\"get_audio\"")) {
                onNotesChanged?.invoke()
            }
        }
    }

    private fun useCases() = (appContext as NotepadApplication).container.noteUseCases

    private suspend fun applyWriteNow(payload: JSONObject): JSONObject {
        val action = payload.optString("action")
        val id = payload.optString(JSON_ID).toLongOrNull() ?: 0L
        return when (action) {
            "save" -> saveNote(id, payload)
            "save_audio" -> saveAudioNote(id, payload)
            "get_audio" -> readAudioNote(payload)
            "pin", "trash", "archive", "unarchive", "restore" -> if (id == 0L) {
                JSONObject().put(JSON_ERROR, MSG_NO_NOTE)
            } else {
                applyIdAction(action, id, payload)
            }
            else -> JSONObject().put(JSON_ERROR, MSG_UNKNOWN_ACTION)
        }
    }

    private suspend fun saveNote(id: Long, payload: JSONObject): JSONObject {
        val tags = mutableListOf<String>()
        val array = payload.optJSONArray("tags")
        if (array != null) {
            for (index in 0 until array.length()) {
                val tag = array.optString(index).trim()
                if (tag.isNotEmpty()) tags.add(tag)
            }
        }
        val saved = useCases().saveNote(
            id = id,
            title = payload.optString("title"),
            content = payload.optString(JSON_CONTENT),
            colorIndex = payload.optInt(JSON_COLOR_INDEX, 0),
            tags = tags,
            isPinned = if (payload.has("pinned")) payload.optBoolean("pinned") else null,
            clientId = payload.optString("clientId").takeIf { it.isNotBlank() && it.length <= 64 }
        )
        return JSONObject().put(JSON_ID, saved.id.toString())
    }

    private suspend fun saveAudioNote(id: Long, payload: JSONObject): JSONObject {
        val audioUri = payload.optString("audioUri")
        val base64 = payload.optString("audioBase64")
        val mimeHint = payload.optString("audioMime")
        val peaks = payload.optJSONArray("peaks")
        val media = MediaNotes(appContext)
        val ref = if (audioUri.isNotBlank()) {
            media.storeUploadedAudioFromUri(audioUri, mimeHint, peaks)
        } else {
            media.storeUploadedAudio(base64, mimeHint, peaks)
        }
            ?: return JSONObject().put(JSON_ERROR, "Could not save audio recording.")
        val existingTitle = payload.optString("title").trim()
        val existingContent = payload.optString(JSON_CONTENT)
        val mergedContent = if (existingContent.isBlank()) ref else "$ref\n$existingContent"
        val tags = mutableListOf<String>()
        val array = payload.optJSONArray("tags")
        if (array != null) {
            for (index in 0 until array.length()) {
                val tag = array.optString(index).trim()
                if (tag.isNotEmpty()) tags.add(tag)
            }
        }
        val saved = useCases().saveNote(
            id = id,
            title = existingTitle.ifBlank { "Voice note" },
            content = mergedContent,
            colorIndex = payload.optInt(JSON_COLOR_INDEX, 0),
            tags = tags,
            isPinned = if (payload.has("pinned")) payload.optBoolean("pinned") else null,
            clientId = payload.optString("clientId").takeIf { it.isNotBlank() && it.length <= 64 }
        )
        return JSONObject()
            .put(JSON_ID, saved.id.toString())
            .put("audioRef", ref)
            .put(JSON_CONTENT, mergedContent)
    }

    private fun readAudioNote(payload: JSONObject): JSONObject {
        val ref = payload.optString("ref").trim()
        if (ref.isBlank()) return JSONObject().put(JSON_ERROR, "Missing audio reference.")
        val media = MediaNotes(appContext)
        val base64 = media.readAudioBase64(ref)
            ?: return JSONObject().put(JSON_ERROR, "Audio file unavailable or too large for preview.")
        return JSONObject()
            .put("ref", ref)
            .put("base64", base64)
            .put("mime", media.mimeTypeFor(ref))
    }

    private suspend fun applyIdAction(action: String, id: Long, payload: JSONObject): JSONObject {
        val notes = useCases()
        when (action) {
            "pin" -> notes.togglePin(id, payload.optBoolean("pinned"))
            "trash" -> notes.trashNote(id)
            "archive" -> notes.archiveNote.moveToArchive(id)
            "unarchive" -> notes.archiveNote.restoreFromArchive(id)
            "restore" -> notes.restoreNote(id)
        }
        return JSONObject().put(JSON_ID, id.toString())
    }

    private fun complete(requestId: String?, result: BridgeResult) {
        val key = requestId ?: return
        pending.remove(key)?.complete(result)
    }

    private fun headersToJson(headers: Map<String, String>): String {
        val json = JSONObject()
        headers.forEach { (name, value) -> json.put(name, value) }
        return json.toString()
    }

    companion object {
        const val COMPANION_PACKAGE = "com.deepanjanxyz.notepad.core"
        const val INSTALL_PERMISSION_REQUIRED = "install.permission_required"

        /** Extra keys and kind understood by the companion's MediaPromptActivity. */
        const val MEDIA_EXTRA_REQUEST_ID = "request_id"
        const val MEDIA_EXTRA_KIND = "kind"
        const val MEDIA_EXTRA_PERMISSION = "permission"
        const val MEDIA_KIND_PERMISSION = "permission"
        const val MEDIA_KIND_START_AUDIO = "start_audio"
        const val MEDIA_PROMPT_ACTIVITY =
            "com.deepanjanxyz.notepad.core.media.MediaPromptActivity"

        private const val BIND_ACTION = "com.deepanjanxyz.notepad.core.BIND_CORE"
        private const val BIND_TIMEOUT_MS = 5_000L
        private const val REQUEST_TIMEOUT_MS = 20_000L
        private const val INSTALL_TIMEOUT_MS = 300_000L
        private const val ERROR_UNAVAILABLE = -1
        private const val ERROR_TIMEOUT = -2
    }
}

private const val WRITE_CAPABILITY = "notes.write"
private const val WRITE_RESULT_CAPABILITY = "notes.write.result"
private const val INSTALL_STATE_CAPABILITY = "install.state"

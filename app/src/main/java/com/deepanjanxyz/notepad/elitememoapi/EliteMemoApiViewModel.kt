package com.deepanjanxyz.notepad.elitememoapi

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.deepanjanxyz.notepad.data.NoteRepositoryProvider
import com.deepanjanxyz.notepad.domain.model.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** The lifecycle of one channel's install, as reported by the companion. */
enum class WebAction { NONE, STARTING, STOPPING }

enum class InstallStage { IDLE, DOWNLOADING, VERIFYING, READY, PROMPTED, PERMISSION, FAILED }

/** Everything the update cards need to draw a real, per-channel progress bar. */
data class InstallState(
    val stage: InstallStage = InstallStage.IDLE,
    val bytesRead: Long = 0L,
    val totalBytes: Long = -1L,
    val bytesPerSecond: Long = 0L,
    val path: String = "",
    val message: String? = null
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) {
            (bytesRead.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
}

data class AudioStopResult(
    val stopped: Boolean,
    val audioRef: String? = null,
    val error: String? = null,
    val warning: String? = null
)

data class AudioLevelStatus(
    val level: Int = 0,
    val recording: Boolean = false,
    val paused: Boolean = false,
    val permissionGranted: Boolean = true,
    val connected: Boolean = true
)

data class EliteMemoApiUiState(
    val companionInstalled: Boolean = false,
    val connected: Boolean = false,
    val companionBound: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val releases: Map<ReleaseChannel, ReleaseEntry> = emptyMap(),
    val installs: Map<ReleaseChannel, InstallState> = emptyMap(),
    val permissionPrompt: Boolean = false,
    val installedVersion: String = "",
    val installedVersionCode: Long = 0L,
    val webUrl: String? = null,
    val serverRunning: Boolean = false,
    val hasSavedPassword: Boolean = false,
    val savedPort: Int = 8477,
    val statusChecked: Boolean = false,
    val webBusy: Boolean = false,
    val webAction: WebAction = WebAction.NONE,
    val certFingerprint: String? = null,
    val certValid: Boolean? = null,
    val certExpiresAt: String? = null
)

/**
 * State for the Elite Memo Pro API screen.
 *
 * The app itself never touches the network: every call goes through the companion, which is
 * the only one holding the INTERNET permission.
 */
// A releases request succeeded when its status lands in this range.
private const val HTTP_OK_FIRST = 200
private const val HTTP_OK_LAST = 299

class EliteMemoApiViewModel(application: Application) : AndroidViewModel(application) {
    private val bridge = EliteMemoApiBridge(application)
    private val repository = NoteRepositoryProvider.create(application)
    private val _uiState = MutableStateFlow(EliteMemoApiUiState())
    val uiState: StateFlow<EliteMemoApiUiState> = _uiState.asStateFlow()
    private var republishJob: Job? = null
    @Volatile
    private var cachedAssetsJson: String? = null

    init {
        _uiState.value = EliteMemoApiUiState(
            installedVersion = installedVersion(),
            installedVersionCode = installedVersionCode()
        )
        bridge.onNotesChanged = { republish() }
        observeNotesForLiveSync()
        refresh()
    }

    /** Watches the local database so edits/deletes made in the app sync to the browser in real time. */
    private fun observeNotesForLiveSync() {
        viewModelScope.launch(Dispatchers.IO) {
            var first = true
            repository.getAllNotes().collect { notes ->
                if (first) {
                    first = false
                    return@collect
                }
                if (!_uiState.value.serverRunning && _uiState.value.webUrl.isNullOrBlank()) return@collect
                if (!bridge.isConnected()) return@collect
                pushNotesSnapshot(notes)
            }
        }
    }

    /** Sends only the fresh notes snapshot without restarting the server or re-sending assets. */
    private fun republish() {
        republishJob?.cancel()
        republishJob = viewModelScope.launch(Dispatchers.IO) {
            delay(120L)
            val notes = repository.getAllNotes().first()
            pushNotesSnapshot(notes)
        }
    }

    private suspend fun pushNotesSnapshot(notes: List<Note>) {
        val payload = JSONObject()
            .put(JSON_ACTION, ACTION_UPDATE_NOTES)
            .put(JSON_NOTES, notesJson(notes))
        bridge.invoke(WEB_CAPABILITY, payload.toString())
    }

    /** Lightweight live status check called on resume and refresh, without waiting on GitHub. */
    fun refreshWebStatus() {
        viewModelScope.launch {
            if (!bridge.isCompanionInstalled()) return@launch
            if (!bridge.connect()) return@launch
            _uiState.value = _uiState.value.copy(companionInstalled = true, companionBound = true, connected = true)
            syncWebStatus()
        }
    }

    /** Queries the companion so returning to the app shows the live running server state. */
    private suspend fun syncWebStatus() {
        val payload = JSONObject().put(JSON_ACTION, ACTION_STATUS).toString()
        val result = bridge.invoke(WEB_CAPABILITY, payload)
        if (result is BridgeResult.Capability) {
            val body = runCatching { JSONObject(result.payloadJson) }.getOrNull()
            val assetsLoaded = body?.optBoolean("assetsLoaded", true) ?: true
            applyWebResult(result)
            if (_uiState.value.serverRunning) {
                if (!assetsLoaded) {
                    val notes = repository.getAllNotes().first()
                    val sharePayload = JSONObject()
                        .put(JSON_ACTION, ACTION_SHARE)
                        .put(JSON_NOTES, notesJson(notes))
                        .put(JSON_ASSETS, assetsJson())
                        .toString()
                    applyWebResult(bridge.invoke(WEB_CAPABILITY, sharePayload))
                } else {
                    republish()
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            if (!bridge.isCompanionInstalled()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = false,
                    connected = false,
                    companionBound = false,
                    loading = false,
                    error = MSG_COMPANION_NOT_INSTALLED
                )
                return@launch
            }
            if (!bridge.connect()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = true,
                    connected = false,
                    companionBound = false,
                    loading = false,
                    error = "Could not reach Elite Memo Pro API. Open it once, then try again."
                )
                return@launch
            }
            // Mark bound & connected immediately so the server controls stay visible
            // even while the GitHub releases check is still in flight or offline.
            _uiState.value = _uiState.value.copy(
                companionInstalled = true,
                companionBound = true,
                connected = true
            )
            syncWebStatus()
            when (
                val result = bridge.request(
                    method = "GET",
                    url = ReleaseCatalog.RELEASES_URL,
                    headers = ReleaseCatalog.requestHeaders
                )
            ) {
                is BridgeResult.Response -> {
                    val releases = releasesOf(result)
                    _uiState.value = _uiState.value.copy(
                        connected = true,
                        loading = false,
                        releases = ReleaseCatalog.latestPerChannel(releases, _uiState.value.installedVersionCode),
                        error = if (result.statusCode in HTTP_OK_FIRST..HTTP_OK_LAST) {
                            null
                        } else {
                            "HTTP ${result.statusCode}"
                        }
                    )
                }

                is BridgeResult.Failure -> _uiState.value = _uiState.value.copy(
                    connected = true,
                    loading = false,
                    error = result.message
                )

                is BridgeResult.InstallPrompted -> _uiState.value = _uiState.value.copy(
                    loading = false
                )

                is BridgeResult.Capability -> _uiState.value = _uiState.value.copy(
                    loading = false
                )
            }
        }
    }

    /** The releases a response carries, or none when the request did not succeed. */
    private fun releasesOf(result: BridgeResult.Response): List<ReleaseEntry> =
        if (result.statusCode in HTTP_OK_FIRST..HTTP_OK_LAST) {
            ReleaseCatalog.parse(String(result.body, Charsets.UTF_8))
        } else {
            emptyList()
        }

    fun shareWithBrowser(notes: List<Note>, port: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(webBusy = true, webAction = WebAction.STARTING, error = null)
            ensureConnected()?.let { reason ->
                _uiState.value = _uiState.value.copy(webBusy = false, webAction = WebAction.NONE, error = reason)
                return@launch
            }
            val payloadObj = JSONObject()
                .put(JSON_ACTION, ACTION_SHARE)
                .put(JSON_NOTES, notesJson(notes))
                .put(JSON_ASSETS, assetsJson())
                .put("port", port.toIntOrNull() ?: 0)
            if (password.isNotEmpty()) {
                payloadObj.put("password", password)
            }
            val result = bridge.invoke(WEB_CAPABILITY, payloadObj.toString())
            applyWebResult(result)
        }
    }

    /** Starts the companion recorder; returns null on success or a reason on failure. */
    suspend fun startAudio(): String? {
        ensureConnected()?.let { return it }
        val payload = JSONObject().put(JSON_KIND, AUDIO_START_KIND).toString()
        return when (val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)) {
            is BridgeResult.Capability -> runCatching {
                val response = JSONObject(result.payloadJson)
                response.optString(JSON_ERROR).ifEmpty {
                    if (response.optBoolean(JSON_RECORDING, false)) null
                    else RECORDER_START_FAILURE
                }
            }.getOrDefault(RECORDER_START_FAILURE)

            is BridgeResult.Failure -> result.message
            else -> RECORDER_START_FAILURE
        }
    }

    suspend fun pauseAudio(): Boolean = sendAudioCommand("audio.pause", "paused")

    suspend fun resumeAudio(): Boolean = sendAudioCommand("audio.resume", "resumed")

    /** Peak amplitude of the last buffer, for drawing the real waveform. */
    suspend fun audioLevel(): Int = audioLevelStatus().level

    /** Polls live recording level, active state, and mic permission status from the companion. */
    suspend fun audioLevelStatus(): AudioLevelStatus {
        val payload = JSONObject().put("kind", "audio.level").toString()
        val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
        if (result !is BridgeResult.Capability) {
            return AudioLevelStatus(connected = false, recording = false)
        }
        return runCatching {
            val obj = JSONObject(result.payloadJson)
            AudioLevelStatus(
                level = obj.optInt("level", 0),
                recording = obj.optBoolean(JSON_RECORDING, false),
                paused = obj.optBoolean("paused", false),
                permissionGranted = obj.optBoolean("permission", true),
                connected = true
            )
        }.getOrDefault(AudioLevelStatus(connected = false, recording = false))
    }

    private suspend fun sendAudioCommand(kind: String, key: String): Boolean {
        val payload = JSONObject().put("kind", kind).toString()
        val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
        if (result !is BridgeResult.Capability) return false
        return runCatching { JSONObject(result.payloadJson).optBoolean(key, false) }.getOrDefault(false)
    }

    /** Stops the recorder and returns the stored audio reference, or null. */
    suspend fun stopAudio(): AudioStopResult {
        ensureConnected()?.let { return AudioStopResult(stopped = false, error = it) }
        val payload = JSONObject().put("kind", "audio.stop").toString()
        val rawPayload = (bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload) as? BridgeResult.Capability)
            ?.payloadJson
        val body = rawPayload?.let { runCatching { JSONObject(it) }.getOrNull() }
        val error = body?.optString(JSON_ERROR)?.takeIf { it.isNotBlank() }
        val warning = body?.optString("warning")?.takeIf { it.isNotBlank() }
        val audioRef = if (error == null) {
            rawPayload?.let { MediaNotes(getApplication()).storeRecording(it) }
        } else {
            null
        }
        return when {
            rawPayload == null -> AudioStopResult(stopped = false, error = "The recording could not be stopped.")
            error != null -> AudioStopResult(stopped = true, error = error, warning = warning)
            audioRef != null -> AudioStopResult(stopped = true, audioRef = audioRef, warning = warning)
            else -> AudioStopResult(stopped = true, error = "The recording could not be saved.", warning = warning)
        }
    }

    /** Saves a voice note with its title and text in one note. */
    fun saveVoiceNote(title: String, notes: String, audioRef: String) {
        viewModelScope.launch {
            val content = if (notes.isBlank()) audioRef else "$audioRef\n\n$notes"
            repository.insertOrUpdate(
                Note(
                    title = title.ifBlank { "Voice note" },
                    content = content,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun stopSharing() {
        republishJob?.cancel()
        _uiState.value = _uiState.value.copy(
            webBusy = true,
            webAction = WebAction.STOPPING,
            error = null
        )
        viewModelScope.launch {
            ensureConnected()?.let { reason ->
                _uiState.value = _uiState.value.copy(
                    webBusy = false,
                    webAction = WebAction.NONE,
                    error = reason
                )
                return@launch
            }
            val payload = JSONObject().put("action", "stop").toString()
            applyWebResult(bridge.invoke(WEB_CAPABILITY, payload))
        }
    }

    private fun applyWebResult(result: BridgeResult) {
        when (result) {
            is BridgeResult.Capability -> {
                if (result.status != 0) {
                    val errBody = runCatching { JSONObject(result.payloadJson) }.getOrNull()
                    val errMsg = errBody?.optString(JSON_ERROR).orEmpty().ifBlank {
                        "Update Elite Memo Pro API and Force Stop it to sync live server status."
                    }
                    _uiState.value = _uiState.value.copy(
                        webBusy = false,
                        webAction = WebAction.NONE,
                        error = errMsg
                    )
                    return
                }
                val body = runCatching { JSONObject(result.payloadJson) }.getOrNull()
                val url = body?.optString("url").orEmpty()
                val running = body?.optBoolean("running", url.isNotBlank()) ?: false
                val isLive = running && url.isNotBlank()
                val hasPassword = if (body != null && body.has("hasPassword")) {
                    body.optBoolean("hasPassword")
                } else {
                    _uiState.value.hasSavedPassword
                }
                val savedPort = body?.optInt("port", 0)?.takeIf { it > 0 } ?: _uiState.value.savedPort
                val problem = body?.optString(JSON_ERROR).orEmpty()
                val fingerprint = body?.optString("fingerprint").orEmpty()
                val certValid = if (body != null && body.has("certValid")) body.optBoolean("certValid") else null
                val certExpiresAt = body?.optString("certExpiresAt").orEmpty()
                _uiState.value = _uiState.value.copy(
                    webBusy = false,
                    webAction = WebAction.NONE,
                    statusChecked = true,
                    serverRunning = isLive,
                    hasSavedPassword = hasPassword,
                    savedPort = savedPort,
                    webUrl = if (isLive) url else null,
                    certFingerprint = if (!isLive || fingerprint.isBlank()) null else fingerprint,
                    certValid = if (!isLive) null else certValid,
                    certExpiresAt = if (!isLive || certExpiresAt.isBlank()) null else certExpiresAt,
                    error = if (problem.isBlank()) null else problem
                )
            }

            is BridgeResult.Failure -> _uiState.value = _uiState.value.copy(
                webBusy = false,
                webAction = WebAction.NONE,
                error = result.message
            )

            else -> _uiState.value = _uiState.value.copy(webBusy = false, webAction = WebAction.NONE)
        }
    }

    /**
     * The web UI files, read from this app's own assets. The companion serves whatever it is
     * handed, so changing the page never requires updating the companion.
     */
    private fun assetsJson(): String {
        cachedAssetsJson?.let { return it }
        val assets = getApplication<Application>().assets
        val bundle = JSONObject()
        WEB_ASSET_FILES.forEach { path ->
            val bytes = runCatching {
                assets.open("webui/$path").use { it.readBytes() }
            }.getOrNull()
            if (bytes == null) {
                // The page needs every file in this list. A missing one leaves the browser
                // on "Connecting…" with dead buttons, so say which file never made it in.
                android.util.Log.w(
                    "EliteMemoApi",
                    "The browser workspace is missing webui/$path."
                )
                return@forEach
            }
            bundle.put(path, String(bytes, Charsets.UTF_8))
        }
        return bundle.toString().also { cachedAssetsJson = it }
    }

    private fun notesJson(notes: List<Note>): String {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(
                JSONObject()
                    .put(JSON_ID, note.id.toString())
                    .put(JSON_TITLE, note.title)
                    .put(JSON_CONTENT, note.content)
                    .put("label", note.tags.firstOrNull().orEmpty())
                    .put("updatedAt", note.updatedAt)
                    .put(JSON_COLOR_INDEX, note.colorIndex)
                    .put(JSON_PINNED, note.isPinned)
                    .put(JSON_ARCHIVED, note.inArchive)
                    .put(JSON_TAGS, note.tags.joinToString(","))
            )
        }
        return array.toString()
    }

    fun install(entry: ReleaseEntry) {
        val apkUrl = entry.apkUrl ?: return
        val incomingCode = entry.versionCode?.toLong() ?: return
        if (incomingCode <= _uiState.value.installedVersionCode) return
        val channel = entry.channel
        // Another tap while the APK is still coming down would start a second download of
        // the same file, and both of them write to the same cache path.
        val stage = _uiState.value.installs[channel]?.stage
        if (stage == InstallStage.DOWNLOADING ||
            stage == InstallStage.VERIFYING ||
            stage == InstallStage.READY
        ) {
            return
        }
        viewModelScope.launch {
            val meter = SpeedMeter()
            putInstall(
                channel,
                InstallState(
                    stage = InstallStage.DOWNLOADING,
                    totalBytes = entry.apkSizeBytes ?: UNKNOWN_TOTAL
                )
            )
            _uiState.value = _uiState.value.copy(
                loading = false,
                error = null,
                permissionPrompt = false
            )
            val result = bridge.installRelease(apkUrl, entry.tag) { progress ->
                applyInstallProgress(channel, entry, progress, meter)
            }
            finishInstall(channel, result)
        }
    }

    private fun applyInstallProgress(
        channel: ReleaseChannel,
        entry: ReleaseEntry,
        progress: InstallProgress,
        meter: SpeedMeter
    ) {
        // A progress event can still land after the request has already finished, and
        // writing it would put the channel back into DOWNLOADING for good.
        val current = _uiState.value.installs[channel]?.stage
        if (current == InstallStage.PROMPTED || current == InstallStage.FAILED) return
        val stage = when (progress.stage) {
            "downloading" -> InstallStage.DOWNLOADING
            "verifying" -> InstallStage.VERIFYING
            "ready" -> InstallStage.READY
            "permission" -> InstallStage.PERMISSION
            else -> InstallStage.DOWNLOADING
        }
        putInstall(
            channel,
            InstallState(
                stage = stage,
                bytesRead = progress.bytesRead,
                totalBytes = progress.totalBytes.takeIf { it > 0L }
                    ?: (entry.apkSizeBytes ?: UNKNOWN_TOTAL),
                bytesPerSecond = meter.sample(progress.bytesRead),
                path = progress.path
            )
        )
        if (stage == InstallStage.PERMISSION) {
            _uiState.value = _uiState.value.copy(permissionPrompt = true)
        }
    }

    private fun finishInstall(channel: ReleaseChannel, result: BridgeResult) {
        when (result) {
            is BridgeResult.InstallPrompted -> {
                val current = _uiState.value.installs[channel] ?: InstallState()
                putInstall(
                    channel,
                    current.copy(stage = InstallStage.PROMPTED, bytesPerSecond = 0L)
                )
            }

            is BridgeResult.Failure -> {
                // Only the companion's own permission answer counts here. A timeout or a
                // disconnect that arrives after the permission stage is still a failure.
                val permission =
                    result.message == EliteMemoApiBridge.INSTALL_PERMISSION_REQUIRED
                putInstall(
                    channel,
                    InstallState(
                        stage = if (permission) InstallStage.PERMISSION else InstallStage.FAILED,
                        message = if (permission) null else result.message
                    )
                )
                // A disconnect or timeout after the permission stage still ends the install,
                // so the prompt must go with it instead of hanging over the failure.
                _uiState.value = _uiState.value.copy(permissionPrompt = permission)
            }

            else -> Unit
        }
    }

    fun dismissPermissionPrompt() {
        _uiState.value = _uiState.value.copy(permissionPrompt = false)
    }

    /**
     * The companion owns the microphone permission, so the app asks it to show the system
     * dialog from this visible screen. Returns an intent for an activity-result launcher.
     */
    fun microphonePermissionIntent(): Intent =
        bridge.permissionRequestIntent(Manifest.permission.RECORD_AUDIO)

    /** Intent that opens the companion's translucent activity to start microphone recording. */
    fun startAudioActivityIntent(): Intent = bridge.startAudioIntent()

    /** Reads whether the companion's foreground start_audio trampoline actually began recording. */
    fun startAudioRecordingSucceeded(payloadJson: String?): Boolean = runCatching {
        JSONObject(payloadJson.orEmpty()).optBoolean(JSON_RECORDING, false)
    }.getOrDefault(false)

    /** Reads any error string returned by the companion's foreground start_audio trampoline. */
    fun startAudioError(payloadJson: String?): String? = runCatching {
        JSONObject(payloadJson.orEmpty()).optString(JSON_ERROR, "").takeIf { it.isNotBlank() }
    }.getOrNull()

    /** Reads the `granted` flag the companion's permission screen returns. */
    fun permissionGranted(payloadJson: String?): Boolean = runCatching {
        JSONObject(payloadJson.orEmpty()).optBoolean("granted", false)
    }.getOrDefault(false)

    /** Reads whether the user hit the system permission prompt limit ("Don't ask again"). */
    fun permissionPermanentlyDenied(payloadJson: String?): Boolean = runCatching {
        JSONObject(payloadJson.orEmpty()).optBoolean("permanentlyDenied", false)
    }.getOrDefault(false)

    /** Makes sure a session exists before a media call, returning a reason on failure. */
    private suspend fun ensureConnected(): String? {
        if (bridge.isConnected()) return null
        val failure = when {
            !bridge.isCompanionInstalled() -> MSG_COMPANION_NOT_INSTALLED
            !bridge.connect() -> "Open Elite Memo Pro API once, then try again."
            else -> null
        }
        if (failure == null) {
            _uiState.value = _uiState.value.copy(companionBound = true, connected = true)
        }
        return failure
    }

    private fun putInstall(channel: ReleaseChannel, state: InstallState) {
        // Progress arrives on the bridge's own thread, so the map is updated in one
        // atomic step instead of reading, copying and writing it back.
        _uiState.update { current ->
            current.copy(installs = current.installs + (channel to state))
        }
    }

    override fun onCleared() {
        bridge.disconnect()
    }

    private fun installedVersion(): String = runCatching {
        getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
            .versionName
    }.getOrNull().orEmpty()

    @Suppress("DEPRECATION")
    private fun installedVersionCode(): Long = runCatching {
        val info = getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            info.versionCode.toLong()
        }
    }.getOrDefault(0L)
}

private const val WEB_CAPABILITY = "web.ui"
private const val MEDIA_CAPTURE_CAPABILITY = "media.capture"
private const val RECORDER_START_FAILURE = "The recorder did not start."
private const val JSON_ACTION = "action"
private const val ACTION_SHARE = "share"
        const val ACTION_STATUS = "status"
        const val ACTION_UPDATE_NOTES = "update_notes"
private const val JSON_ASSETS = "assets"
private const val JSON_NOTES = "notes"
private const val JSON_KIND = "kind"
private const val AUDIO_START_KIND = "audio.start"
private const val JSON_RECORDING = "recording"
private const val JSON_ID = "id"
private const val JSON_CONTENT = "content"
private const val JSON_COLOR_INDEX = "colorIndex"
private const val JSON_ERROR = "error"
private const val JSON_TITLE = "title"
private const val JSON_PINNED = "pinned"
private const val JSON_ARCHIVED = "archived"
private const val JSON_TAGS = "tags"
private const val MSG_COMPANION_NOT_INSTALLED = "Elite Memo Pro API is not installed."
private const val UNKNOWN_TOTAL = -1L
private const val MILLIS_PER_SECOND = 1_000L

/** Turns the streamed byte counts into a per-second rate between two progress events. */
private class SpeedMeter {
    private var lastBytes = 0L
    private var lastAt = SystemClock.elapsedRealtime()

    fun sample(bytes: Long): Long {
        val now = SystemClock.elapsedRealtime()
        val elapsed = (now - lastAt).coerceAtLeast(1L)
        val delta = (bytes - lastBytes).coerceAtLeast(0L)
        if (bytes > 0L) {
            lastBytes = bytes
            lastAt = now
        }
        return (delta * MILLIS_PER_SECOND) / elapsed
    }
}

// These are the files the browser workspace actually uses. They are plain text, so
// nothing is generated at build time any more.
private val WEB_ASSET_FILES = listOf(
    "index.html",
    "cert.html",
    "css/tokens.css",
    "css/layout.css",
    "css/components.css",
    "css/editor.css",
    "css/enhance.css",
    "js/notes.js",
    "js/block-editor.js",
    "js/mic.js",
    "js/live.js",
    "js/enhance.js"
)

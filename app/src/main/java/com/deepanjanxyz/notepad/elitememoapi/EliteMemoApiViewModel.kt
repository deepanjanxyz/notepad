package com.deepanjanxyz.notepad.elitememoapi

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.deepanjanxyz.notepad.data.NoteRepositoryProvider
import com.deepanjanxyz.notepad.domain.model.Note
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** The lifecycle of one channel's install, as reported by the companion. */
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

data class EliteMemoApiUiState(
    val companionInstalled: Boolean = false,
    val connected: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val releases: Map<ReleaseChannel, ReleaseEntry> = emptyMap(),
    val installs: Map<ReleaseChannel, InstallState> = emptyMap(),
    val permissionPrompt: Boolean = false,
    val installedVersion: String = "",
    val webUrl: String? = null
)

/**
 * State for the Elite Memo Pro API screen.
 *
 * The app itself never touches the network: every call goes through the companion, which is
 * the only one holding the INTERNET permission.
 */
class EliteMemoApiViewModel(application: Application) : AndroidViewModel(application) {
    private val bridge = EliteMemoApiBridge(application)
    private val repository = NoteRepositoryProvider.create(application)
    private val _uiState = MutableStateFlow(EliteMemoApiUiState())
    val uiState: StateFlow<EliteMemoApiUiState> = _uiState.asStateFlow()

    init {
        _uiState.value = EliteMemoApiUiState(installedVersion = installedVersion())
        bridge.onNotesChanged = { republish() }
        refresh()
    }

    /** Sends the fresh snapshot after a write, so the browser shows what the app now holds. */
    private fun republish() {
        viewModelScope.launch {
            val notes = repository.getAllNotes().first()
            val payload = JSONObject()
                .put("action", "share")
                .put("notes", notesJson(notes))
                .put("assets", assetsJson())
            bridge.invoke(WEB_CAPABILITY, payload.toString())
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            if (!bridge.isCompanionInstalled()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = false,
                    connected = false,
                    loading = false,
                    error = "Elite Memo Pro API is not installed."
                )
                return@launch
            }
            if (!bridge.connect()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = true,
                    connected = false,
                    loading = false,
                    error = "Could not reach Elite Memo Pro API. Open it once, then try again."
                )
                return@launch
            }
            when (
                val result = bridge.request(
                    method = "GET",
                    url = ReleaseCatalog.RELEASES_URL,
                    headers = ReleaseCatalog.requestHeaders
                )
            ) {
                is BridgeResult.Response -> {
                    val releases = if (result.statusCode in 200..299) {
                        ReleaseCatalog.parse(String(result.body, Charsets.UTF_8))
                    } else {
                        emptyList()
                    }
                    _uiState.value = _uiState.value.copy(
                        connected = true,
                        loading = false,
                        releases = ReleaseCatalog.latestPerChannel(releases),
                        error = if (result.statusCode in 200..299) {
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

    fun shareWithBrowser(notes: List<Note>, port: String, password: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            val payload = JSONObject()
                .put("action", "share")
                .put("notes", notesJson(notes))
                .put("assets", assetsJson())
                .put("port", port.toIntOrNull() ?: 0)
                .put("password", password)
                .toString()
            val result = bridge.invoke(WEB_CAPABILITY, payload)
            applyWebResult(result)
        }
    }

    fun stopSharing() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            val payload = JSONObject().put("action", "stop").toString()
            applyWebResult(bridge.invoke(WEB_CAPABILITY, payload))
        }
    }

    private fun applyWebResult(result: BridgeResult) {
        when (result) {
            is BridgeResult.Capability -> {
                val body = runCatching { JSONObject(result.payloadJson) }.getOrNull()
                val url = body?.optString("url").orEmpty()
                val problem = body?.optString("error").orEmpty()
                _uiState.value = _uiState.value.copy(
                    loading = false,
                    webUrl = if (url.isBlank()) null else url,
                    error = if (problem.isBlank()) null else problem
                )
            }

            is BridgeResult.Failure -> _uiState.value = _uiState.value.copy(
                loading = false,
                error = result.message
            )

            else -> _uiState.value = _uiState.value.copy(loading = false)
        }
    }

    /**
     * The web UI files, read from this app's own assets. The companion serves whatever it is
     * handed, so changing the page never requires updating the companion.
     */
    private fun assetsJson(): String {
        val assets = getApplication<Application>().assets
        val bundle = JSONObject()
        WEB_ASSET_FILES.forEach { path ->
            val bytes = runCatching {
                assets.open("webui/$path").use { it.readBytes() }
            }.getOrNull() ?: return@forEach
            // The WebAssembly module is binary, so it travels base64 encoded.
            if (path.endsWith(".wasm")) {
                bundle.put(
                    "$path.b64",
                    android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                )
            } else {
                bundle.put(path, String(bytes, Charsets.UTF_8))
            }
        }
        return bundle.toString()
    }

    private fun notesJson(notes: List<Note>): String {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(
                JSONObject()
                    .put("id", note.id.toString())
                    .put("title", note.title)
                    .put("content", note.content)
                    .put("label", note.tags.firstOrNull().orEmpty())
                    .put("updatedAt", note.updatedAt)
                    .put("colorIndex", note.colorIndex)
                    .put("pinned", note.isPinned)
                    .put("archived", note.inArchive)
                    .put("tags", note.tags.joinToString(","))
            )
        }
        return array.toString()
    }

    fun install(entry: ReleaseEntry) {
        val apkUrl = entry.apkUrl ?: return
        val channel = entry.channel
        if (_uiState.value.installs[channel]?.stage == InstallStage.DOWNLOADING) return
        viewModelScope.launch {
            val meter = SpeedMeter()
            putInstall(
                channel,
                InstallState(
                    stage = InstallStage.DOWNLOADING,
                    totalBytes = entry.apkSizeBytes ?: UNKNOWN_TOTAL
                )
            )
            _uiState.value = _uiState.value.copy(error = null, permissionPrompt = false)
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
                val permission =
                    result.message == EliteMemoApiBridge.INSTALL_PERMISSION_REQUIRED ||
                        _uiState.value.installs[channel]?.stage == InstallStage.PERMISSION
                putInstall(
                    channel,
                    InstallState(
                        stage = if (permission) InstallStage.PERMISSION else InstallStage.FAILED,
                        message = if (permission) null else result.message
                    )
                )
                if (permission) {
                    _uiState.value = _uiState.value.copy(permissionPrompt = true)
                }
            }

            else -> Unit
        }
    }

    fun dismissPermissionPrompt() {
        _uiState.value = _uiState.value.copy(permissionPrompt = false)
    }

    private fun putInstall(channel: ReleaseChannel, state: InstallState) {
        _uiState.value = _uiState.value.copy(
            installs = _uiState.value.installs + (channel to state)
        )
    }

    override fun onCleared() {
        bridge.disconnect()
        super.onCleared()
    }

    private fun installedVersion(): String = runCatching {
        getApplication<Application>().packageManager
            .getPackageInfo(getApplication<Application>().packageName, 0)
            .versionName
    }.getOrNull().orEmpty()
}

private const val WEB_CAPABILITY = "web.ui"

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

private const val MILLIS_PER_SECOND = 1_000L
private const val UNKNOWN_TOTAL = -1L

private val WEB_ASSET_FILES = listOf(
    "index.html",
    "css/tokens.css",
    "css/layout.css",
    "css/components.css",
    "css/editor.css",
    "js/api.js",
    "js/state.js",
    "js/editor.js",
    "js/glue.js",
    "pkg/elite_memo_web.js",
    "pkg/elite_memo_web_bg.wasm"
)

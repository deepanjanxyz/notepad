package com.deepanjanxyz.notepad.elitememoapi

import android.app.Application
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

data class EliteMemoApiUiState(
    val companionInstalled: Boolean = false,
    val connected: Boolean = false,
    val companionBound: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val releases: Map<ReleaseChannel, ReleaseEntry> = emptyMap(),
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
                    companionBound = false,
                    loading = false,
                    error = "Could not reach Elite Memo Pro API. Open it once, then try again."
                )
                return@launch
            }
            _uiState.value = _uiState.value.copy(companionBound = true)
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

    /** Records a voice note through the companion and stores it as a note of this app. */
    fun captureVoiceNote() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            val payload = JSONObject()
                .put("kind", "audio")
                .put("durationMs", VOICE_NOTE_MS)
                .toString()
            val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
            _uiState.value = _uiState.value.copy(loading = false)
            when (result) {
                is BridgeResult.Capability -> {
                    val content = MediaNotes(getApplication()).storeRecording(result.payloadJson)
                    if (content == null) {
                        _uiState.value = _uiState.value.copy(error = "The recording could not be saved.")
                        return@launch
                    }
                    repository.insertOrUpdate(
                        Note(
                            title = "Voice note",
                            content = content,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                is BridgeResult.Failure -> _uiState.value =
                    _uiState.value.copy(error = result.message)

                else -> Unit
            }
        }
    }

    /** Saves a recording the capture screen handed back through an activity result. */
    fun storeCapturedVoice(payloadJson: String) {
        viewModelScope.launch {
            val content = MediaNotes(getApplication()).storeRecording(payloadJson)
            if (content == null) {
                _uiState.value = _uiState.value.copy(error = "The recording could not be saved.")
                return@launch
            }
            repository.insertOrUpdate(
                Note(
                    title = "Voice note",
                    content = content,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    /** Starts the companion recorder; returns null on success or a reason on failure. */
    suspend fun startAudio(): String? {
        val payload = JSONObject().put("kind", "audio.start").toString()
        return when (val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)) {
            is BridgeResult.Capability -> runCatching {
                JSONObject(result.payloadJson).optString("error").ifEmpty { null }
            }.getOrNull()

            is BridgeResult.Failure -> result.message
            else -> "The recorder did not start."
        }
    }

    suspend fun pauseAudio(): Boolean = sendAudioCommand("audio.pause", "paused")

    suspend fun resumeAudio(): Boolean = sendAudioCommand("audio.resume", "resumed")

    /** Peak amplitude of the last buffer, for drawing the real waveform. */
    suspend fun audioLevel(): Int {
        val payload = JSONObject().put("kind", "audio.level").toString()
        val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
        if (result !is BridgeResult.Capability) return 0
        return runCatching { JSONObject(result.payloadJson).optInt("level", 0) }.getOrDefault(0)
    }

    private suspend fun sendAudioCommand(kind: String, key: String): Boolean {
        val payload = JSONObject().put("kind", kind).toString()
        val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
        if (result !is BridgeResult.Capability) return false
        return runCatching { JSONObject(result.payloadJson).optBoolean(key, false) }.getOrDefault(false)
    }

    /** Stops the recorder and returns the stored audio reference, or null. */
    suspend fun stopAudio(): String? {
        val payload = JSONObject().put("kind", "audio.stop").toString()
        val result = bridge.invoke(MEDIA_CAPTURE_CAPABILITY, payload)
        if (result !is BridgeResult.Capability) return null
        return MediaNotes(getApplication()).storeRecording(result.payloadJson)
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
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            val result = bridge.installRelease(apkUrl, entry.tag)
            _uiState.value = _uiState.value.copy(
                loading = false,
                error = (result as? BridgeResult.Failure)?.message
            )
        }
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
private const val MEDIA_CAPTURE_CAPABILITY = "media.capture"
private const val VOICE_NOTE_MS = 120_000L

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

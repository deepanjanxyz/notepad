package com.deepanjanxyz.notepad.elitememoapi

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class EliteMemoApiUiState(
    val companionInstalled: Boolean = false,
    val connected: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val releases: Map<ReleaseChannel, ReleaseEntry> = emptyMap(),
    val installedVersion: String = ""
)

/**
 * State for the Elite Memo Pro API screen.
 *
 * The app itself never touches the network: every call goes through the companion, which is
 * the only one holding the INTERNET permission.
 */
class EliteMemoApiViewModel(application: Application) : AndroidViewModel(application) {
    private val bridge = EliteMemoApiBridge(application)
    private val _uiState = MutableStateFlow(EliteMemoApiUiState())
    val uiState: StateFlow<EliteMemoApiUiState> = _uiState.asStateFlow()

    init {
        _uiState.value = EliteMemoApiUiState(installedVersion = installedVersion())
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            if (!bridge.isCompanionInstalled()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = false,
                    connected = false,
                    loading = false
                )
                return@launch
            }
            if (!bridge.connect()) {
                _uiState.value = _uiState.value.copy(
                    companionInstalled = true,
                    connected = false,
                    loading = false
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
            }
        }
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

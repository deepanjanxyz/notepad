@file:Suppress("LongMethod", "MagicNumber")

package com.deepanjanxyz.notepad.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deepanjanxyz.notepad.R
import com.deepanjanxyz.notepad.ui.components.BetaAndNewBadges
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiBridge
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiUiState
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiViewModel
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import com.deepanjanxyz.notepad.elitememoapi.WebAction
import com.deepanjanxyz.notepad.elitememoapi.InstallStage
import com.deepanjanxyz.notepad.elitememoapi.InstallState
import com.deepanjanxyz.notepad.elitememoapi.ReleaseChannel
import com.deepanjanxyz.notepad.elitememoapi.ReleaseEntry
import java.util.Locale

/**
 * The update centre. Everything that needs a permission is delegated to the companion app, so
 * Elite Memo Pro itself stays permission-free; this screen only reflects the companion's state
 * and renders the download progress it streams back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EliteMemoApiScreen(
    onNavigateBack: () -> Unit,
    notes: List<Note>,
    modifier: Modifier = Modifier,
    viewModel: EliteMemoApiViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var portText by remember { mutableStateOf(DEFAULT_PORT.toString()) }
    var passwordText by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshWebStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var portTouched by remember { mutableStateOf(false) }
    LaunchedEffect(state.savedPort, state.statusChecked) {
        if (state.statusChecked && !portTouched && state.savedPort in MIN_PORT..MAX_PORT) {
            portText = state.savedPort.toString()
        }
    }
    val portValue = portText.toIntOrNull()
    val portValid = portValue != null && portValue in MIN_PORT..MAX_PORT
    val passwordValid = passwordText.length >= MIN_PASSWORD_LENGTH || (passwordText.isEmpty() && state.hasSavedPassword)

    BackHandler(onBack = onNavigateBack)

    if (state.permissionPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPermissionPrompt,
            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
            title = { Text(stringResource(R.string.elite_memo_api_permission_dialog_title)) },
            text = { Text(stringResource(R.string.elite_memo_api_permission_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        openInstallSettings(context)
                        viewModel.dismissPermissionPrompt()
                    }
                ) {
                    Text(stringResource(R.string.elite_memo_api_permission_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPermissionPrompt) {
                    Text(stringResource(R.string.elite_memo_api_permission_dialog_dismiss))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.elite_memo_api_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(Icons.Filled.Refresh, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            StatusHero(state = state, onRefresh = viewModel::refresh)

            Spacer(modifier = Modifier.height(16.dp))

            if (!state.connected && !state.companionBound) {
                CompanionCard(
                    state = state,
                    onConnect = viewModel::refresh,
                    onOpenReleases = { openUrl(context, RELEASES_PAGE) },
                    onOpenWebsite = { openUrl(context, WEBSITE) }
                )
                return@Column
            }

            val availableChannels = ReleaseChannel.entries.filter { state.releases[it] != null }
            if (availableChannels.isEmpty() && !state.loading && state.error == null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.elite_memo_api_up_to_date),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            } else {
                availableChannels.forEach { channel ->
                    val entry = state.releases[channel] ?: return@forEach
                    ChannelCard(
                        channel = channel,
                        entry = entry,
                        install = state.installs[channel] ?: InstallState(),
                        enabled = !state.loading,
                        onInstall = viewModel::install,
                        onOpen = { selected -> openUrl(context, selected.htmlUrl) },
                        onAllowInstalls = { openInstallSettings(context) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            WebShareCard(
                state = state,
                portText = portText,
                passwordText = passwordText,
                passwordVisible = passwordVisible,
                portValid = portValid,
                passwordValid = passwordValid,
                onPortChange = { portTouched = true; portText = it.filter(Char::isDigit).take(5) },
                onPasswordChange = { passwordText = it },
                onTogglePassword = { passwordVisible = !passwordVisible },
                onShare = { viewModel.shareWithBrowser(notes, portText, passwordText) },
                onStop = viewModel::stopSharing,
                onCopyUrl = { url -> copyToClipboard(context, url) }
            )

            Spacer(modifier = Modifier.height(16.dp))

            TextButton(
                onClick = { openUrl(context, WEBSITE) },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.elite_memo_api_visit_website))
            }
        }
    }
}

@Composable
private fun StatusHero(state: EliteMemoApiUiState, onRefresh: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(connected = state.connected)
                Spacer(modifier = Modifier.width(8.dp))
                if (state.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onRefresh, enabled = !state.loading) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.elite_memo_api_refresh))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(
                    R.string.elite_memo_api_current_version,
                    state.installedVersion
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.error?.let { message ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(connected: Boolean) {
    val container = if (connected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val content = if (connected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(color = container, contentColor = content, shape = CircleShape) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                if (connected) Icons.Filled.CheckCircle else Icons.Filled.CloudOff,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(
                    if (connected) {
                        R.string.elite_memo_api_status_online
                    } else {
                        R.string.elite_memo_api_status_offline
                    }
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CompanionCard(
    state: EliteMemoApiUiState,
    onConnect: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenWebsite: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (state.companionInstalled) {
                            R.string.elite_memo_api_status_offline
                        } else {
                            R.string.elite_memo_api_status_missing
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.elite_memo_api_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.elite_memo_api_locked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onConnect, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.elite_memo_api_connect))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenReleases, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.elite_memo_api_open_releases))
            }
            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = onOpenWebsite,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.elite_memo_api_visit_website))
            }
        }
    }
}

private data class ChannelStyle(
    val labelRes: Int,
    val container: Color,
    val onContainer: Color
)

@Composable
private fun channelStyle(channel: ReleaseChannel): ChannelStyle {
    val scheme = MaterialTheme.colorScheme
    return when (channel) {
        ReleaseChannel.STABLE -> ChannelStyle(
            R.string.elite_memo_api_channel_stable,
            scheme.primaryContainer,
            scheme.onPrimaryContainer
        )
        ReleaseChannel.BETA -> ChannelStyle(
            R.string.elite_memo_api_channel_beta,
            scheme.tertiaryContainer,
            scheme.onTertiaryContainer
        )
        ReleaseChannel.ALPHA -> ChannelStyle(
            R.string.elite_memo_api_channel_alpha,
            scheme.secondaryContainer,
            scheme.onSecondaryContainer
        )
    }
}

@Composable
private fun ChannelCard(
    channel: ReleaseChannel,
    entry: ReleaseEntry?,
    install: InstallState,
    enabled: Boolean,
    onInstall: (ReleaseEntry) -> Unit,
    onOpen: (ReleaseEntry) -> Unit,
    onAllowInstalls: () -> Unit
) {
    val style = channelStyle(channel)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = style.container,
                    contentColor = style.onContainer,
                    shape = CircleShape
                ) {
                    Text(
                        text = stringResource(style.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = entry?.tag ?: stringResource(R.string.elite_memo_api_no_release),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (entry != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val publishedText = stringResource(
                    R.string.elite_memo_api_published,
                    publishedDate(entry.publishedAt)
                )
                val sizeText = entry.apkSizeBytes?.let {
                    " \u00b7 " + stringResource(
                        R.string.elite_memo_api_size,
                        formatBytes(it)
                    )
                }.orEmpty()
                val abiText = entry.apkAbi?.replace("-", " ").orEmpty().ifEmpty {
                    stringResource(R.string.elite_memo_api_universal)
                }
                Text(
                    text = "$publishedText$sizeText \u00b7 $abiText".trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                InstallStatus(
                    install = install,
                    fallbackTotal = entry.apkSizeBytes ?: -1L,
                    onAllowInstalls = onAllowInstalls
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { onInstall(entry) },
                        enabled = enabled && entry.apkUrl != null &&
                            install.stage != InstallStage.DOWNLOADING &&
                            install.stage != InstallStage.VERIFYING
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.elite_memo_api_install))
                    }
                    OutlinedButton(onClick = { onOpen(entry) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.elite_memo_api_open_release))
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallStatus(
    install: InstallState,
    fallbackTotal: Long,
    onAllowInstalls: () -> Unit
) {
    when (install.stage) {
        InstallStage.DOWNLOADING, InstallStage.VERIFYING ->
            DownloadStatus(install = install, fallbackTotal = fallbackTotal)

        InstallStage.READY -> StatusLine(
            icon = Icons.Filled.Download,
            text = stringResource(R.string.elite_memo_api_ready),
            tone = MaterialTheme.colorScheme.onSurfaceVariant
        )

        InstallStage.PROMPTED -> StatusLine(
            icon = Icons.Filled.CheckCircle,
            text = stringResource(R.string.elite_memo_api_installer_opened),
            tone = MaterialTheme.colorScheme.primary
        )

        InstallStage.PERMISSION -> PermissionStatus(onAllowInstalls = onAllowInstalls)

        InstallStage.FAILED -> StatusLine(
            icon = Icons.Filled.Error,
            text = install.message ?: stringResource(R.string.elite_memo_api_error_generic),
            tone = MaterialTheme.colorScheme.error
        )

        InstallStage.IDLE -> Unit
    }
}

@Composable
private fun DownloadStatus(install: InstallState, fallbackTotal: Long) {
    val total = if (install.totalBytes > 0L) install.totalBytes else fallbackTotal
    val fraction = install.fraction
    val verifying = install.stage == InstallStage.VERIFYING
    if (verifying || fraction == null) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (verifying) {
                stringResource(R.string.elite_memo_api_verifying)
            } else {
                stringResource(
                    R.string.elite_memo_api_progress,
                    formatBytes(install.bytesRead),
                    if (total > 0L) formatBytes(total) else "?"
                )
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.weight(1f))
        if (!verifying && install.bytesPerSecond > 0L) {
            Text(
                text = stringResource(
                    R.string.elite_memo_api_speed,
                    formatBytes(install.bytesPerSecond)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    if (install.path.isNotBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.elite_memo_api_saved_to, install.path),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PermissionStatus(onAllowInstalls: () -> Unit) {
    Text(
        text = stringResource(R.string.elite_memo_api_permission_title),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.elite_memo_api_permission_body),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(onClick = onAllowInstalls) {
        Icon(
            Icons.Filled.Settings,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.elite_memo_api_allow_installs))
    }
}

@Composable
private fun StatusLine(icon: ImageVector, text: String, tone: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tone, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = tone,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WebShareCard(
    state: EliteMemoApiUiState,
    portText: String,
    passwordText: String,
    passwordVisible: Boolean,
    portValid: Boolean,
    passwordValid: Boolean,
    onPortChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePassword: () -> Unit,
    onShare: () -> Unit,
    onStop: () -> Unit,
    onCopyUrl: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.elite_memo_api_web_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    BetaAndNewBadges()
                }
                if (state.serverRunning && !state.webUrl.isNullOrBlank()) {
                    val pulseTransition = rememberInfiniteTransition(label = "server_running_pulse")
                    val pulseScale by pulseTransition.animateFloat(
                        initialValue = 0.85f,
                        targetValue = 1.65f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "pulse_scale"
                    )
                    val pulseAlpha by pulseTransition.animateFloat(
                        initialValue = 0.65f,
                        targetValue = 0f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "pulse_alpha"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .graphicsLayer {
                                        scaleX = pulseScale
                                        scaleY = pulseScale
                                        alpha = pulseAlpha
                                    }
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            text = stringResource(R.string.elite_memo_api_web_running),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.elite_memo_api_web_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            val webUrl = state.webUrl
            if (!state.serverRunning || webUrl == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = onPortChange,
                        label = { Text(stringResource(R.string.elite_memo_api_port_label)) },
                        singleLine = true,
                        isError = portText.isNotEmpty() && !portValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    val passwordState = rememberTextFieldState(passwordText)
                    LaunchedEffect(passwordState) {
                        snapshotFlow { passwordState.text.toString() }
                            .collect { onPasswordChange(it) }
                    }
                    OutlinedSecureTextField(
                        state = passwordState,
                        label = { Text(stringResource(R.string.elite_memo_api_password_label)) },
                        textObfuscationMode = if (passwordVisible) {
                            TextObfuscationMode.Visible
                        } else {
                            TextObfuscationMode.Hidden
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = onTogglePassword) {
                                Icon(
                                    if (passwordVisible) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.weight(1.4f)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when {
                        portText.isNotEmpty() && !portValid -> stringResource(R.string.elite_memo_api_port_invalid)
                        state.hasSavedPassword && passwordText.isEmpty() -> stringResource(R.string.elite_memo_api_password_saved_hint)
                        else -> stringResource(R.string.elite_memo_api_password_hint)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                val isStarting = state.webAction == WebAction.STARTING
                val orbitPrimary = MaterialTheme.colorScheme.primary
                val orbitTertiary = MaterialTheme.colorScheme.tertiary
                val orbitTransition = rememberInfiniteTransition(label = "start_orbit")
                val startProgress by orbitTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1600, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "start_snake_progress"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (isStarting) {
                                drawPerimeterSnake(
                                    progress = startProgress,
                                    headColor = orbitPrimary,
                                    tailColor = orbitTertiary,
                                    strokeWidthPx = 2.5.dp.toPx(),
                                    padPx = 2.dp.toPx(),
                                    snakeFraction = 0.28f
                                )
                            }
                        }
                        .padding(if (isStarting) 2.dp else 0.dp)
                ) {
                    Button(
                        onClick = onShare,
                        enabled = (state.connected || state.companionBound) && !state.webBusy && portValid && passwordValid,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isStarting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.elite_memo_api_web_starting))
                        } else {
                            Text(stringResource(R.string.elite_memo_api_web_share))
                        }
                    }
                }
            } else {
                ConnectionSecurityStatus(
                    httpsActive = webUrl.startsWith("https://"),
                    certValid = state.certValid,
                    fingerprint = state.certFingerprint,
                    expiresAt = state.certExpiresAt,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.elite_memo_api_web_url, webUrl),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isStopping = state.webAction == WebAction.STOPPING
                    val liveColor = MaterialTheme.colorScheme.primary
                    val liveTransition = rememberInfiniteTransition(label = "stop_live_orbit")
                    val liveProgress by liveTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 2800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "live_snake_progress"
                    )
                    Box(
                        modifier = Modifier
                            .drawBehind {
                                drawPerimeterSnake(
                                    progress = liveProgress,
                                    headColor = liveColor,
                                    tailColor = liveColor.copy(alpha = 0.15f),
                                    strokeWidthPx = 2.dp.toPx(),
                                    padPx = 1.5.dp.toPx(),
                                    snakeFraction = 0.24f
                                )
                            }
                            .padding(2.dp)
                    ) {
                        OutlinedButton(onClick = onStop, enabled = !state.webBusy) {
                            if (isStopping) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.elite_memo_api_web_stopping))
                            } else {
                                Text(stringResource(R.string.elite_memo_api_web_stop))
                            }
                        }
                    }
                    OutlinedButton(onClick = { onCopyUrl(webUrl) }) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.elite_memo_api_copy_url))
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.elite_memo_api_web_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Elite Memo Pro", text))
}

private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (exception: ActivityNotFoundException) {
        Log.w(TAG, "No app can open the release page.", exception)
    }
}

private fun openInstallSettings(context: Context) {
    val packageUri = "package:${EliteMemoApiBridge.COMPANION_PACKAGE}".toUri()
    val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val direct = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(direct)
            true
        } catch (exception: ActivityNotFoundException) {
            Log.w(TAG, "No install-permission screen for this package.", exception)
            false
        }
    } else {
        false
    }
    if (!opened) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (exception: ActivityNotFoundException) {
            Log.w(TAG, "No application settings screen for this package.", exception)
        }
    }
}

private fun publishedDate(raw: String): String =
    if (raw.length >= ISO_DATE_LENGTH) raw.substring(0, ISO_DATE_LENGTH) else raw

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    return if (bytes >= BYTES_PER_MIB) {
        String.format(Locale.US, "%.1f MB", bytes / BYTES_PER_MIB)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / BYTES_PER_KIB)
    }
}

private const val WEBSITE = "https://memo.deepanjan.xyz/"
private const val TAG = "EliteMemoApiScreen"
private const val RELEASES_PAGE = "https://github.com/deepanjanxyz/notepad/releases"
private const val DEFAULT_PORT = 8477
private const val MIN_PORT = 1024
private const val MAX_PORT = 65535
private const val MIN_PASSWORD_LENGTH = 8
private const val ISO_DATE_LENGTH = 10
private const val BYTES_PER_KIB = 1024.0
private const val BYTES_PER_MIB = BYTES_PER_KIB * 1024.0


/** Draws a smooth glowing snake tracing strictly along the stationary rounded border. */
private fun DrawScope.drawPerimeterSnake(
    progress: Float,
    headColor: Color,
    tailColor: Color,
    strokeWidthPx: Float,
    padPx: Float,
    snakeFraction: Float
) {
    val rect = Rect(
        left = -padPx,
        top = -padPx,
        right = size.width + padPx,
        bottom = size.height + padPx
    )
    val radius = (rect.height / 2f).coerceAtLeast(0f)
    val fullPath = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(radius, radius)))
    }
    // Subtle static track around the stationary rounded button.
    drawPath(
        path = fullPath,
        color = headColor.copy(alpha = 0.14f),
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
    )
    val measure = PathMeasure().apply { setPath(fullPath, forceClosed = true) }
    val totalLength = measure.length
    if (totalLength <= 0f) return
    val snakeLength = totalLength * snakeFraction
    val segments = 12
    val segmentLength = snakeLength / segments
    val headPos = (progress % 1f) * totalLength
    for (i in 0 until segments) {
        val t = (i + 1).toFloat() / segments.toFloat() // 0 = tail tip, 1 = bright head
        val segStart = (headPos - snakeLength + i * segmentLength + totalLength * 2f) % totalLength
        val segEnd = (segStart + segmentLength * 1.15f)
        val alpha = 0.12f + 0.88f * (t * t)
        val color = Color(
            red = tailColor.red + (headColor.red - tailColor.red) * t,
            green = tailColor.green + (headColor.green - tailColor.green) * t,
            blue = tailColor.blue + (headColor.blue - tailColor.blue) * t,
            alpha = alpha
        )
        val segPath = Path()
        if (segEnd <= totalLength) {
            measure.getSegment(segStart, segEnd, segPath, startWithMoveTo = true)
        } else {
            measure.getSegment(segStart, totalLength, segPath, startWithMoveTo = true)
            measure.getSegment(0f, segEnd - totalLength, segPath, startWithMoveTo = true)
        }
        drawPath(
            path = segPath,
            color = color,
            style = Stroke(
                width = strokeWidthPx * (0.65f + 0.45f * t),
                cap = StrokeCap.Round
            )
        )
    }
}

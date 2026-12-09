package com.deepanjanxyz.notepad.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deepanjanxyz.notepad.R
import com.deepanjanxyz.notepad.elitememoapi.EliteMemoApiViewModel
import com.deepanjanxyz.notepad.elitememoapi.ReleaseChannel
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.elitememoapi.ReleaseEntry
import android.content.Intent
import android.net.Uri

/**
 * The smallest possible bridge UI: connection state, the three release channels and the two
 * actions that need the companion (install a build, or open its release page).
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
    val portValue = portText.toIntOrNull()
    val portValid = portValue != null && portValue in MIN_PORT..MAX_PORT
    val passwordValid = passwordText.length >= MIN_PASSWORD_LENGTH

    BackHandler(onBack = onNavigateBack)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.elite_memo_api_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (state.connected) {
                            stringResource(R.string.elite_memo_api_status_connected)
                        } else {
                            stringResource(R.string.elite_memo_api_status_missing)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            R.string.elite_memo_api_current_version,
                            state.installedVersion
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.loading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    }
                    state.error?.let { message ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (!state.connected) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = viewModel::refresh,
                    enabled = !state.loading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.elite_memo_api_connect))
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.elite_memo_api_locked_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.elite_memo_api_web_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.elite_memo_api_web_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    val webUrl = state.webUrl
                    if (webUrl == null) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                            label = { Text(stringResource(R.string.elite_memo_api_port_label)) },
                            singleLine = true,
                            isError = portText.isNotEmpty() && !portValid,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = passwordText,
                            onValueChange = { passwordText = it },
                            label = { Text(stringResource(R.string.elite_memo_api_password_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (portText.isNotEmpty() && !portValid) {
                                stringResource(R.string.elite_memo_api_port_invalid)
                            } else {
                                stringResource(R.string.elite_memo_api_password_hint)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                viewModel.shareWithBrowser(notes, portText, passwordText)
                            },
                            enabled = state.connected && !state.loading &&
                                portValid && passwordValid
                        ) {
                            Text(stringResource(R.string.elite_memo_api_web_share))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.elite_memo_api_web_url, webUrl),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::stopSharing,
                            enabled = !state.loading
                        ) {
                            Text(stringResource(R.string.elite_memo_api_web_stop))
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

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.elite_memo_api_channels),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            ReleaseChannel.entries.forEach { channel ->
                ChannelRow(
                    channel = channel,
                    entry = state.releases[channel],
                    enabled = state.connected && !state.loading,
                    onInstall = { entry -> viewModel.install(entry) },
                    onOpen = { entry ->
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(entry.htmlUrl))
                        )
                    }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedButton(
                onClick = viewModel::refresh,
                enabled = !state.loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.elite_memo_api_refresh))
            }
        }
    }
}

@Composable
private fun ChannelRow(
    channel: ReleaseChannel,
    entry: ReleaseEntry?,
    enabled: Boolean,
    onInstall: (ReleaseEntry) -> Unit,
    onOpen: (ReleaseEntry) -> Unit
) {
    val label = when (channel) {
        ReleaseChannel.STABLE -> stringResource(R.string.elite_memo_api_channel_stable)
        ReleaseChannel.BETA -> stringResource(R.string.elite_memo_api_channel_beta)
        ReleaseChannel.ALPHA -> stringResource(R.string.elite_memo_api_channel_alpha)
    }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = entry?.tag ?: stringResource(R.string.elite_memo_api_no_release),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (entry != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Button(
                    onClick = { onInstall(entry) },
                    enabled = enabled && entry.apkUrl != null
                ) {
                    Text(stringResource(R.string.elite_memo_api_install))
                }
                OutlinedButton(onClick = { onOpen(entry) }) {
                    Text(stringResource(R.string.elite_memo_api_open_release))
                }
            }
        }
    }
}

private const val DEFAULT_PORT = 8477
private const val MIN_PORT = 1024
private const val MAX_PORT = 65535
private const val MIN_PASSWORD_LENGTH = 8

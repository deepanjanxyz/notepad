package com.deepanjanxyz.notepad.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deepanjanxyz.notepad.R
import com.deepanjanxyz.notepad.backup.BackupFolder
import com.deepanjanxyz.notepad.backup.DownloadsBackup
import com.deepanjanxyz.notepad.backup.EncryptedBackup
import com.deepanjanxyz.notepad.backup.EncryptedBackupFile
import com.deepanjanxyz.notepad.backup.EncryptedBackupStatus
import com.deepanjanxyz.notepad.backup.EncryptedBackupWriter
import com.deepanjanxyz.notepad.backup.MarkdownCopy
import com.deepanjanxyz.notepad.backup.MarkdownImport
import com.deepanjanxyz.notepad.backup.BackupParseResult
import com.deepanjanxyz.notepad.backup.parseBackupJson
import com.deepanjanxyz.notepad.domain.model.Note
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.ui.components.ActionTooltip
import com.deepanjanxyz.notepad.ui.components.EncryptedBackupExportDialog
import com.deepanjanxyz.notepad.ui.components.EncryptedBackupRestoreDialog
import com.deepanjanxyz.notepad.ui.components.BetaAndNewBadges
import com.deepanjanxyz.notepad.ui.components.NewFeatureBadge
import com.deepanjanxyz.notepad.ui.viewmodel.AutoBackupStatus
import com.deepanjanxyz.notepad.ui.viewmodel.ImportOutcome
import com.deepanjanxyz.notepad.ui.viewmodel.NotesUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The settings screen: the theme, the lock, the backups and the import.
 *
 * `LongMethod` and `CyclomaticComplexMethod` are recorded in the detekt baseline:
 * its state, its callbacks and its layout are read together on purpose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: NotesUiState,
    notes: List<Note>,
    autoBackupStatus: AutoBackupStatus?,
    importOutcome: ImportOutcome?,
    onThemeChange: (String) -> Unit,
    onLockToggle: (Boolean) -> Unit,
    onLabelAppearanceChange: (Boolean) -> Unit,
    onMixedChecklistChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit,
    onBackUpNow: (String) -> Unit,
    onImportBackup: (List<Note>, List<Label>) -> Unit,
    onImportOutcomeShown: () -> Unit,
    markdownCopy: MarkdownCopy,
    encryptedBackup: EncryptedBackupWriter,
    onOpenEliteMemoApi: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val versionName = getAppVersionName(context)
    // The companion row only exists when the companion app is actually installed; without it
    // the settings screen stays exactly as it was.
    var companionInstalled by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {
        companionInstalled = runCatching {
            context.packageManager.getPackageInfo(COMPANION_PACKAGE, 0)
        }.isSuccess
        onPauseOrDispose { }
    }

    var showLanguageDialog by remember { mutableStateOf(false) }
    var selectedLanguage by remember {
        mutableStateOf(context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)
            .getString("app_language", "en") ?: "en")
    }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var showCompanionBetaDialog by remember { mutableStateOf(false) }
    var companionBetaDontShowChecked by remember { mutableStateOf(false) }
    var companionBetaDismissed by remember {
        mutableStateOf(
            context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)
                .getBoolean("companion_beta_dialog_dismissed", false)
        )
    }
    var availableBackups by remember { mutableStateOf(listOf<DownloadsBackup.Entry>()) }
    // How many backup files are actually present, detected from the folder.
    var backupFileCount by remember { mutableStateOf(0) }

    // The backup that is actually on disk, read back from Downloads so the screen
    // never reports a save that did not happen.
    var backupInfo by remember { mutableStateOf<DownloadsBackup.Info?>(null) }

    // Whether the folder holding the backup still has to be handed over.
    var offerFolder by remember { mutableStateOf(false) }
    // Whether it has been handed over, so the Restore dialog knows whether asking
    // for it is still the way to see a backup from an earlier installation.
    var folderGranted by remember { mutableStateOf(false) }
    // Set when the folder is asked for from the Restore dialog, where the point is
    // to read the backup already in it rather than to write a new one over it.
    var grantForRestore by remember { mutableStateOf(false) }
    var folderPermissionLost by remember { mutableStateOf(false) }
    var showFolderPermissionPrompt by remember { mutableStateOf(false) }
    var promptDismissedThisVisit by remember { mutableStateOf(false) }

    LaunchedEffect(autoBackupStatus, showRestoreDialog, uiState.autoBackup) {
        val (info, entries) = withContext(Dispatchers.IO) {
            DownloadsBackup.info(context) to DownloadsBackup.list(context)
        }
        backupInfo = info
        backupFileCount = entries.size
        withContext(Dispatchers.IO) { DownloadsBackup.cleanUpCopies(context) }
        // A backup written by an earlier installation cannot be replaced through
        // the media store, and every write would be saved beside it under a new
        // name. Handing the folder over is the way out, so it is offered as soon
        // as the app can see that this has happened.
        val granted = withContext(Dispatchers.IO) { DownloadsBackup.hasFolderAccess(context) }
        folderGranted = granted
        val permissionLost = withContext(Dispatchers.IO) {
            !granted && BackupFolder.isPermissionLost(context)
        }
        folderPermissionLost = permissionLost
        val stuckCopies = withContext(Dispatchers.IO) { DownloadsBackup.needsFolderAccess(context) }
        offerFolder = !granted && (stuckCopies || autoBackupStatus?.error != null || permissionLost)
        if (permissionLost && uiState.autoBackup && !promptDismissedThisVisit && !showRestoreDialog) {
            showFolderPermissionPrompt = true
        }
    }

    // The export reports through its own outcome. An import is counted by the
    // import outcome the screen already shows, so nothing is reported twice.
    val markdownStatus by markdownCopy.status.collectAsStateWithLifecycle()
    LaunchedEffect(markdownStatus) {
        val status = markdownStatus ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(status.message)
        markdownCopy.clear()
    }

    var showEncryptedExportDialog by remember { mutableStateOf(false) }
    var pendingLegacyWrite by remember { mutableStateOf<(() -> Unit)?>(null) }
    var encryptedImportError by remember { mutableStateOf<String?>(null) }
    var encryptedImportWorking by remember { mutableStateOf(false) }
    val pendingEncryptedImport by encryptedBackup.pendingImport.collectAsStateWithLifecycle()

    val encryptedStatus by encryptedBackup.status.collectAsStateWithLifecycle()
    LaunchedEffect(encryptedStatus) {
        val status = encryptedStatus ?: return@LaunchedEffect
        val message = when (status) {
            is EncryptedBackupStatus.Saved ->
                resources.getString(R.string.encrypted_backup_saved, status.location)
            EncryptedBackupStatus.NoNotes ->
                resources.getString(R.string.encrypted_backup_no_notes)
            EncryptedBackupStatus.TooLarge ->
                resources.getString(R.string.encrypted_backup_too_large)
            EncryptedBackupStatus.Failed ->
                resources.getString(R.string.encrypted_backup_failed)
        }
        snackbarHostState.showSnackbar(message)
        encryptedBackup.clear()
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        scope.launch {
            // Read once, as the picker returns, and cleared here rather than in the
            // success branch: a cancelled or rejected pick would otherwise leave
            // the Restore intent behind, and the next grant - from the Backup
            // card, say - would skip the backup it is there to make.
            val fromRestore = grantForRestore
            grantForRestore = false
            when {
                uri == null -> Unit
                BackupFolder.take(context, uri) -> {
                    // The folder can be read now, so a backup from an earlier
                    // installation is listed and can be restored without being
                    // written over first.
                    folderGranted = true
                    folderPermissionLost = false
                    offerFolder = false
                    showFolderPermissionPrompt = false
                    promptDismissedThisVisit = false
                    // The Backup card reads the folder as well, so its state is
                    // brought up to date here rather than left stale until the
                    // effect above happens to run again.
                    val (info, entries) = withContext(Dispatchers.IO) {
                        DownloadsBackup.info(context) to DownloadsBackup.list(context)
                    }
                    backupInfo = info
                    backupFileCount = entries.size
                    availableBackups = entries
                    if (!fromRestore) onBackUpNow(DownloadsBackup.FILE_NAME)
                }
                else -> snackbarHostState.showSnackbar(
                    "The backup folder has to be the EliteMemoPro folder inside Downloads"
                )
            }
        }
    }

    // Turning auto backup on needs the legacy storage permission on Android 9 and
    // below; on newer versions MediaStore needs no permission at all, so it is
    // only ever requested at the moment the switch is turned on.
    // The import reads the file the user picks, wherever it is: a Markdown file or
    // a zip of them. Nothing is looked up in the app's own folder.
    val markdownPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) markdownCopy.importFrom(uri)
    }

    // A normal JSON backup is a valid pick here; it is only reported as not encrypted.
    val encryptedImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val read = withContext(Dispatchers.IO) {
                    EncryptedBackupFile.read(context, uri)
                }) {
                    is EncryptedBackupFile.ReadResult.Success -> {
                        if (EncryptedBackup.isEncrypted(read.bytes)) {
                            encryptedBackup.setPendingImport(read.name, read.bytes)
                            encryptedImportError = null
                            encryptedImportWorking = false
                        } else {
                            snackbarHostState.showSnackbar(
                                resources.getString(R.string.encrypted_backup_not_encrypted)
                            )
                        }
                    }
                    EncryptedBackupFile.ReadResult.Empty -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.encrypted_backup_file_empty)
                    )
                    EncryptedBackupFile.ReadResult.TooLarge -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.encrypted_backup_file_too_large)
                    )
                    EncryptedBackupFile.ReadResult.Unreadable -> snackbarHostState.showSnackbar(
                        resources.getString(R.string.encrypted_backup_file_unreadable)
                    )
                }
            }
        }
    }

    val storagePermissionMessage = stringResource(R.string.storage_permission_backup)

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            if (granted) {
                onAutoBackupChange(true)
            } else {
                snackbarHostState.showSnackbar(storagePermissionMessage)
            }
        }
    }

    val encryptedExportPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingLegacyWrite
        pendingLegacyWrite = null
        if (granted) {
            action?.invoke()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(storagePermissionMessage)
            }
        }
    }

    fun requestLegacyWrite(action: () -> Unit) {
        val needsPermission = DownloadsBackup.needsLegacyPermission &&
            !DownloadsBackup.hasFolderAccess(context) &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingLegacyWrite = action
            encryptedExportPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }

    fun requestEncryptedExport() = requestLegacyWrite { showEncryptedExportDialog = true }

    fun onAutoBackupToggle(enabled: Boolean) {
        val missingPermission = enabled &&
            DownloadsBackup.needsLegacyPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (missingPermission) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            onAutoBackupChange(enabled)
            if (enabled && folderPermissionLost && !folderGranted && !showRestoreDialog) {
                showFolderPermissionPrompt = true
            }
        }
    }

    fun restoreFromText(text: String) {
        when (val parsed = parseBackupJson(text, context)) {
            is BackupParseResult.Success -> onImportBackup(parsed.notes, parsed.labels)
            is BackupParseResult.Failure -> {
                scope.launch { snackbarHostState.showSnackbar(parsed.reason) }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            input.readBytes().toString(Charsets.UTF_8)
                        }
                    }.getOrNull().orEmpty()
                }
                restoreFromText(text)
            }
        }
    }

    LaunchedEffect(importOutcome) {
        val outcome = importOutcome ?: return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        snackbarHostState.showSnackbar(
            if (outcome.skipped > 0) {
                "Imported ${outcome.imported} note(s), skipped ${outcome.skipped} duplicate(s)"
            } else {
                "Imported ${outcome.imported} note(s)"
            }
        )
        onImportOutcomeShown()
    }

    BackHandler {
        onNavigateBack()
    }

    val totalNotes = notes.size
    val totalPinned = notes.count { it.isPinned }
    val totalWords = notes.sumOf {
        if (it.content.isBlank()) 0 else it.content.trim().split("\\s+".toRegex()).size
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    ActionTooltip(stringResource(R.string.settings_back)) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.settings_back)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Stats Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(6.dp).size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.workspace_statistics),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalNotes",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.total_notes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalPinned",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.pinned),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalWords",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.words),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Theme Settings Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.theme_setting),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        // The chips take the width their labels need and the row scrolls
                        // if they do not fit, so no label is ever clipped.
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("system", stringResource(R.string.theme_system), Icons.Default.SettingsBrightness),
                            Triple("light", stringResource(R.string.theme_light), Icons.Default.LightMode),
                            Triple("dark", stringResource(R.string.theme_dark), Icons.Default.DarkMode)
                        ).forEach { (mode, label, icon) ->
                            val isSelected = uiState.themeMode == mode
                            FilterChip(
                                selected = isSelected,
                                onClick = { onThemeChange(mode) },
                                // One line: the chip sizes to its own label, so "System"
                                // cannot break after "Syste".
                                label = { Text(text = label, maxLines = 1, softWrap = false) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("theme_chip_$mode")
                            )
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.labels_appearance_setting),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            NewFeatureBadge(
                                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 24.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.labels_appearance_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.labelAppearanceEnabled,
                        onCheckedChange = onLabelAppearanceChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.testTag("label_appearance_switch")
                    )
                }
            }

            // Mixed checklist toggle — matches Label Appearance & Language card styling.
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.mixed_checklist_setting),
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            NewFeatureBadge(
                                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 24.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.mixed_checklist_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.mixedChecklistEnabled,
                        onCheckedChange = onMixedChecklistChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.testTag("mixed_checklist_switch")
                    )
                }
            }

            // App language selector. English is the first/default option; Bengali is second.
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth().clickable { showLanguageDialog = true }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Language, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.app_language),
                                modifier = Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            NewFeatureBadge(
                                modifier = Modifier.widthIn(min = 48.dp).heightIn(min = 24.dp)
                            )
                        }
                        Text(
                            when (selectedLanguage) {
                                "bn" -> "বাংলা"
                                "hi" -> "हिन्दी"
                                "es" -> "Español"
                                "es-419" -> "Español (Latinoamérica)"
                                else -> "English"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(stringResource(R.string.language_change), color = MaterialTheme.colorScheme.primary)
                }
            }

            if (showLanguageDialog) {
                AlertDialog(
                    onDismissRequest = { showLanguageDialog = false },
                    title = { Text(stringResource(R.string.choose_language)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val languages = listOf(
                                "en" to "English",
                                "bn" to "বাংলা",
                                "hi" to "हिन्दी",
                                "es" to "Español",
                                "es-419" to "Español (Latinoamérica)"
                            )
                            languages.forEach { (tag, label) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedLanguage = tag
                                            context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)
                                                .edit().putString("app_language", tag).apply()
                                            showLanguageDialog = false
                                            (context as? Activity)?.recreate()
                                        }.padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, modifier = Modifier.weight(1f))
                                    if (tag == NEW_LANGUAGE_TAG) {
                                        NewFeatureBadge()
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    if (selectedLanguage == tag) {
                                        Text("✓", color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showLanguageDialog = false }) {
                            Text(stringResource(R.string.language_close))
                        }
                    }
                )
            }

            // Security Settings Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.size(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.biometric_lock),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.biometric_lock_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = uiState.lockEnabled,
                            onCheckedChange = onLockToggle,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                    }
                }
            }

            // Backup & Restore Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Backup,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.backup_restore),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(
                            R.string.backup_location_desc,
                            DownloadsBackup.locationLabel()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // The real state of the file on disk, never a claimed save.
                    Text(
                        text = backupStatusText(context, backupInfo, autoBackupStatus, backupFileCount),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (backupInfo == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.testTag("backup_status_text")
                    )

                    if (offerFolder) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (folderPermissionLost) {
                                stringResource(
                                    R.string.settings_backup_access_lost,
                                    BackupFolder.FOLDER_NAME
                                )
                            } else {
                                stringResource(R.string.settings_earlier_backup)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                folderLauncher.launch(
                                    BackupFolder.initialUri(BackupFolder.FOLDER_NAME)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backup_folder_button")
                        ) {
                            Text(stringResource(R.string.settings_allow_backup_folder))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auto_backup),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.auto_backup_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.autoBackup,
                            onCheckedChange = { onAutoBackupToggle(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("auto_backup_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (folderPermissionLost && !folderGranted) {
                                    showFolderPermissionPrompt = true
                                } else {
                                    requestLegacyWrite { onBackUpNow(DownloadsBackup.FILE_NAME) }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_notes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Upload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.backup_now))
                        }

                        OutlinedButton(
                            onClick = {
                                // Listing the folder reads the file system and the
                                // media store, so it is kept off the main thread;
                                // the dialog opens once the list is in hand.
                                scope.launch {
                                    availableBackups = withContext(Dispatchers.IO) {
                                        DownloadsBackup.list(context)
                                    }
                                    showFolderPermissionPrompt = false
                                    showRestoreDialog = true
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_notes_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.restore))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.settings_markdown),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    // Export moved to the Notes screen, where the notes being
                    // exported are the ones on screen. What stays here is the way
                    // back in, and it sits beside the sentence that explains it so
                    // the block does not read as an empty row with one button in it.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_markdown_import_desc),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                markdownPicker.launch(MarkdownImport.PICKER_MIME_TYPES)
                            },
                            modifier = Modifier.testTag("markdown_import_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.import_markdown_zip),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.encrypted_backup_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.encrypted_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                requestEncryptedExport()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("encrypted_backup_export_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.encrypted_backup_export),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                encryptedImportPicker.launch(
                                    arrayOf(EncryptedBackup.MIME_TYPE, "application/json")
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("encrypted_backup_import_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.encrypted_backup_import),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // About Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.app_info),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.version_label, versionName),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.about_technology),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(modifier = Modifier.height(12.dp))

                    GitHubLinkRow(
                        label = stringResource(R.string.view_source_github),
                        testTag = "github_source_row",
                        url = "https://github.com/deepanjanxyz/notepad"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    GitHubLinkRow(
                        label = stringResource(R.string.report_issue),
                        testTag = "github_issue_row",
                        url = "https://github.com/deepanjanxyz/notepad/issues"
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Advanced",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (companionInstalled) {
                        SettingsActionRow(
                            label = stringResource(R.string.elite_memo_api_title),
                            testTag = "elite_memo_api_row",
                            onClick = {
                                if (companionBetaDismissed) {
                                    onOpenEliteMemoApi()
                                } else {
                                    companionBetaDontShowChecked = false
                                    showCompanionBetaDialog = true
                                }
                            },
                            subtitle = { BetaAndNewBadges() }
                        )
                    } else {
                        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                        Surface(
                            onClick = { uriHandler.openUri("https://github.com/deepanjanxyz/EliteMemoProAPI/releases") },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(0.55f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.elite_memo_api_title),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                BetaAndNewBadges()
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Install the Elite Memo Pro API companion app to enable",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCompanionBetaDialog) {
        AlertDialog(
            onDismissRequest = { showCompanionBetaDialog = false },
            title = { Text(stringResource(R.string.companion_beta_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.companion_beta_dialog_body))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { companionBetaDontShowChecked = !companionBetaDontShowChecked }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = companionBetaDontShowChecked,
                            onCheckedChange = { companionBetaDontShowChecked = it }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.companion_beta_dialog_dont_show_again),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (companionBetaDontShowChecked) {
                            context.getSharedPreferences("app_preferences", Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean("companion_beta_dialog_dismissed", true)
                                .apply()
                            companionBetaDismissed = true
                        }
                        showCompanionBetaDialog = false
                        onOpenEliteMemoApi()
                    }
                ) {
                    Text(stringResource(R.string.companion_beta_dialog_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCompanionBetaDialog = false }) {
                    Text(stringResource(R.string.labels_cancel))
                }
            }
        )
    }

    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text(stringResource(R.string.settings_restore_notes)) },
            text = {
                Column {
                    if (availableBackups.isEmpty()) {
                        Text(stringResource(R.string.settings_no_backups, DownloadsBackup.locationLabel()))
                        if (!folderGranted) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "A backup may already be there from an earlier installation. " +
                                    "After a reinstall or a data clear this app can no longer see " +
                                    "it, or replace it, until the folder is handed over.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    grantForRestore = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    folderLauncher.launch(
                                        BackupFolder.initialUri(BackupFolder.FOLDER_NAME)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("restore_folder_button")
                            ) {
                                Text(stringResource(R.string.settings_allow_backup_folder))
                            }
                        }
                    } else {
                        availableBackups.forEach { entry ->
                            TextButton(
                                onClick = {
                                    showRestoreDialog = false
                                    scope.launch {
                                        val text = withContext(Dispatchers.IO) {
                                            runCatching { DownloadsBackup.read(context, entry.name) }
                                                .getOrNull()
                                                .orEmpty()
                                        }
                                        restoreFromText(text)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(entry.name, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreDialog = false
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                    modifier = Modifier.testTag("browse_backup_button")
                ) {
                    Text(stringResource(R.string.settings_choose_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text(stringResource(R.string.labels_cancel))
                }
            }
        )
    }

    if (showFolderPermissionPrompt && !folderGranted && !showRestoreDialog) {
        AlertDialog(
            onDismissRequest = {
                showFolderPermissionPrompt = false
                promptDismissedThisVisit = true
            },
            title = { Text(stringResource(R.string.settings_allow_backup_folder)) },
            text = {
                Text(
                    stringResource(
                        R.string.settings_backup_access_lost_dialog,
                        BackupFolder.FOLDER_NAME
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFolderPermissionPrompt = false
                        promptDismissedThisVisit = true
                        grantForRestore = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        folderLauncher.launch(
                            BackupFolder.initialUri(BackupFolder.FOLDER_NAME)
                        )
                    },
                    modifier = Modifier.testTag("regrant_backup_folder_button")
                ) {
                    Text(stringResource(R.string.settings_allow_backup_folder))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showFolderPermissionPrompt = false
                        promptDismissedThisVisit = true
                    }
                ) {
                    Text(stringResource(R.string.labels_cancel))
                }
            }
        )
    }

    if (showEncryptedExportDialog) {
        EncryptedBackupExportDialog(
            onDismiss = { showEncryptedExportDialog = false },
            onConfirm = { password ->
                showEncryptedExportDialog = false
                encryptedBackup.export(password)
            }
        )
    }

    pendingEncryptedImport?.let { pending ->
        EncryptedBackupRestoreDialog(
            fileName = pending.name,
            error = encryptedImportError,
            working = encryptedImportWorking,
            onDismiss = {
                if (!encryptedImportWorking) {
                    encryptedBackup.clearPendingImport()
                    encryptedImportError = null
                }
            },
            onConfirm = { password ->
                if (password.isBlank()) {
                    encryptedImportError = resources.getString(R.string.encrypted_backup_enter_password)
                } else {
                    encryptedImportError = null
                    encryptedImportWorking = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            EncryptedBackup.decrypt(pending.bytes, password)
                        }
                        encryptedImportWorking = false
                        when (result) {
                            is EncryptedBackup.ReadResult.Success -> {
                                encryptedBackup.clearPendingImport()
                                val parsed = withContext(Dispatchers.IO) {
                                    parseBackupJson(result.json, context)
                                }
                                when (parsed) {
                                    is BackupParseResult.Success ->
                                        onImportBackup(parsed.notes, parsed.labels)
                                    is BackupParseResult.Failure -> snackbarHostState.showSnackbar(
                                        parsed.reason
                                    )
                                }
                            }
                            EncryptedBackup.ReadResult.WrongPassword ->
                                encryptedImportError = resources.getString(
                                    R.string.encrypted_backup_wrong_password
                                )
                            EncryptedBackup.ReadResult.Invalid ->
                                encryptedImportError = resources.getString(
                                    R.string.encrypted_backup_invalid_file
                                )
                            EncryptedBackup.ReadResult.NotEncrypted -> {
                                encryptedBackup.clearPendingImport()
                                snackbarHostState.showSnackbar(
                                    resources.getString(R.string.encrypted_backup_not_encrypted)
                                )
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun GitHubLinkRow(label: String, testTag: String, url: String) {
    val context = LocalContext.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_github),
            contentDescription = stringResource(R.string.drawer_github),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Suppress("DEPRECATION")
private fun getAppVersionName(context: Context): String =
    requireNotNull(context.packageManager.getPackageInfo(context.packageName, 0).versionName) {
        "App versionName is missing"
    }

/** Describes the backup on disk, or the last failed attempt. */
private fun backupStatusText(
    context: Context,
    info: DownloadsBackup.Info?,
    status: AutoBackupStatus?,
    fileCount: Int
): String = when {
    status?.error != null -> context.getString(R.string.backup_failed, status.error)
    info == null -> context.getString(R.string.backup_none_status)
    else -> {
        val stamp = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault())
            .format(Date(info.lastModified))
        val count = if (fileCount > 1) context.getString(R.string.backup_files_count, fileCount) else ""
        val where = if (info.name != DownloadsBackup.FILE_NAME) " \u00b7 ${info.name}" else ""
        context.getString(R.string.backup_last_saved, stamp, count, where)
    }
}

/** The most recently added language, marked with the New badge in the picker. */
private const val NEW_LANGUAGE_TAG = "es"

@Composable
private fun SettingsActionRow(
    label: String,
    testTag: String,
    onClick: () -> Unit,
    subtitle: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Filled.Extension,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            subtitle?.invoke()
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(18.dp)
        )
    }
}

private const val COMPANION_PACKAGE = "com.deepanjanxyz.notepad.core"

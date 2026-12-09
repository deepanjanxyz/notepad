package com.deepanjanxyz.notepad.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deepanjanxyz.notepad.EXIT_BACK_WINDOW_MS
import com.deepanjanxyz.notepad.LockScreen
import com.deepanjanxyz.notepad.domain.model.Label
import com.deepanjanxyz.notepad.screenTransitionSpec
import com.deepanjanxyz.notepad.ui.components.AppDrawerContent
import com.deepanjanxyz.notepad.ui.components.CountdownSnackbarHost
import com.deepanjanxyz.notepad.ui.components.LabelManagerDialog
import com.deepanjanxyz.notepad.ui.theme.EliteMemoTheme
import com.deepanjanxyz.notepad.ui.viewmodel.NotesUiState
import com.deepanjanxyz.notepad.ui.viewmodel.NotesViewModel
import com.deepanjanxyz.notepad.ui.viewmodel.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The whole app: the lock screen, or the drawer and whichever screen is showing. */
@Composable
@Suppress("LongMethod") // Root state collection and navigation setup stay together.
internal fun AppRoot(
    viewModel: NotesViewModel,
    onShowBiometricPrompt: () -> Unit,
    onExit: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filteredNotes by viewModel.filteredNotes.collectAsStateWithLifecycle()
    val rawActiveNotes by viewModel.rawActiveNotes.collectAsStateWithLifecycle()
    val archiveNotes by viewModel.archiveNotes.collectAsStateWithLifecycle()
    val trashNotes by viewModel.trashNotes.collectAsStateWithLifecycle()
    val roomLabels by viewModel.roomLabels.collectAsStateWithLifecycle()
    val allTags by viewModel.allTags.collectAsStateWithLifecycle()
    val labelDetails by viewModel.allLabelDetails.collectAsStateWithLifecycle()
    val autoBackupStatus by viewModel.autoBackupStatus.collectAsStateWithLifecycle()
    val importOutcome by viewModel.importOutcome.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val homeSnackbarHostState = remember { SnackbarHostState() }
    val archiveSnackbarHostState = remember { SnackbarHostState() }
    val snackbarHeight = remember { mutableStateOf(0.dp) }

    AppBackHandler(
        drawerState = drawerState,
        currentScreen = uiState.currentScreen,
        scope = scope,
        snackbarHostState = snackbarHostState,
        onExit = onExit
    )

    val routes = ScreenRouteState(
        viewModel = viewModel,
        uiState = uiState,
        filteredNotes = filteredNotes,
        rawActiveNotes = rawActiveNotes,
        archiveNotes = archiveNotes,
        trashNotes = trashNotes,
        allTags = allTags,
        labelDetails = labelDetails,
        autoBackupStatus = autoBackupStatus,
        importOutcome = importOutcome,
        markdownCopy = viewModel.markdownCopy,
        homeSnackbarHostState = homeSnackbarHostState,
        archiveSnackbarHostState = archiveSnackbarHostState,
        snackbarHeight = snackbarHeight,
        drawerState = drawerState,
        scope = scope
    )

    EliteMemoTheme(themeMode = uiState.themeMode) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (uiState.isLocked && uiState.lockEnabled) {
                LockScreen(onUnlockRequest = onShowBiometricPrompt)

                LaunchedEffect(Unit) {
                    onShowBiometricPrompt()
                }
            } else {
                AppDrawerLayout(
                    routes = routes,
                    roomLabels = roomLabels,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

/**
 * Back closes the drawer first; on the home screen a second press within
 * [EXIT_BACK_WINDOW_MS] leaves the app, and the first press says so.
 *
 * Active while the drawer is open and on the home screen, which is the one place
 * back can leave from. Every other screen owns its own back, and `enabled` is the
 * documented way to scope a handler: calling BackHandler inside an `if` would
 * reorder the handlers on recomposition instead.
 */
@Composable
private fun AppBackHandler(
    drawerState: DrawerState,
    currentScreen: Screen,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onExit: () -> Unit
) {
    var lastBackAt by remember { mutableStateOf(0L) }

    BackHandler(enabled = drawerState.isOpen || currentScreen is Screen.Home) {
        val now = System.currentTimeMillis()
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            now - lastBackAt < EXIT_BACK_WINDOW_MS -> onExit()
            else -> {
                lastBackAt = now
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "Press back again to exit",
                        actionLabel = "Exit",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) onExit()
                }
            }
        }
    }

    // The exit prompt belongs to the screen that raised it. Moving away - a screen
    // change, or the drawer opening - takes the prompt and its two-second window
    // with it, so a press elsewhere can never leave the app on the strength of an
    // earlier one, and the Exit action cannot be tapped once an edit has begun.
    LaunchedEffect(currentScreen, drawerState.isOpen) {
        lastBackAt = 0L
        snackbarHostState.currentSnackbarData?.dismiss()
    }
}

/** The navigation drawer, the current screen inside it, and the labels dialog. */
@Composable
private fun AppDrawerLayout(
    routes: ScreenRouteState,
    roomLabels: List<String>,
    snackbarHostState: SnackbarHostState
) {
    fun closeDrawer() {
        routes.scope.launch { routes.drawerState.close() }
    }
    val navigateAndClose: (Screen) -> Unit = { screen ->
        routes.viewModel.navigateTo(screen)
        closeDrawer()
    }
    val filterAndClose: (String?) -> Unit = { tag ->
        routes.viewModel.onTagFilterChange(tag)
        routes.viewModel.navigateTo(Screen.Home)
        closeDrawer()
    }

    ModalNavigationDrawer(
        drawerState = routes.drawerState,
        gesturesEnabled = routes.uiState.currentScreen !is Screen.Editor &&
            !routes.uiState.isSelectionMode,
        drawerContent = {
            DrawerHost(
                uiState = routes.uiState,
                roomLabels = roomLabels,
                labelDetails = routes.displayLabelDetails,
                onFilterAndClose = filterAndClose,
                onNavigateAndClose = navigateAndClose,
                onOpenEditLabels = {
                    routes.viewModel.setEditLabelsDialogVisible(true)
                    closeDrawer()
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                AppSnackbarHosts(
                    exitSnackbarHostState = snackbarHostState,
                    homeSnackbarHostState = routes.homeSnackbarHostState,
                    snackbarHeight = routes.snackbarHeight
                )
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = routes.uiState.currentScreen,
                transitionSpec = screenTransitionSpec(),
                label = "screen_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
                    .clipToBounds()
            ) { screen ->
                ScreenRoutes(routes = routes, screen = screen)
            }
        }
    }

    EditLabelsDialogHost(routes)
}

@Composable
private fun EditLabelsDialogHost(routes: ScreenRouteState) {
    if (routes.uiState.showEditLabelsDialog) {
        EditLabelsHost(
            viewModel = routes.viewModel,
            labels = routes.labelDetails,
            showAppearance = routes.uiState.labelAppearanceEnabled
        )
    }
}

/**
 * The two snackbars, stacked. Whichever appeared first sits at the bottom and the
 * newer one above it, so neither has a fixed slot, and the stack reports its height
 * so the add button can clear it.
 */
@Composable
private fun AppSnackbarHosts(
    exitSnackbarHostState: SnackbarHostState,
    homeSnackbarHostState: SnackbarHostState,
    snackbarHeight: MutableState<Dp>
) {
    val density = LocalDensity.current
    val exitSnackbar = exitSnackbarHostState.currentSnackbarData
    val homeSnackbar = homeSnackbarHostState.currentSnackbarData
    var arrivalCounter by remember { mutableStateOf(0) }
    var exitArrival by remember { mutableStateOf(0) }
    var homeArrival by remember { mutableStateOf(0) }
    LaunchedEffect(exitSnackbar) {
        if (exitSnackbar != null) {
            arrivalCounter += 1
            exitArrival = arrivalCounter
        }
    }
    LaunchedEffect(homeSnackbar) {
        if (homeSnackbar != null) {
            arrivalCounter += 1
            homeArrival = arrivalCounter
        }
    }

    Column(
        modifier = Modifier.navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // The inner column carries no inset, so its measured height is just the
        // snackbars - zero when none is showing - and the button clears exactly that.
        Column(
            modifier = Modifier.onSizeChanged {
                snackbarHeight.value = with(density) { it.height.toDp() }
            },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (exitArrival > homeArrival) {
                key("exit") { SnackbarHost(exitSnackbarHostState) }
                key("home") { CountdownSnackbarHost(homeSnackbarHostState) }
            } else {
                key("home") { CountdownSnackbarHost(homeSnackbarHostState) }
                key("exit") { SnackbarHost(exitSnackbarHostState) }
            }
        }
    }
}

/** The drawer's entries, wired to the navigation they perform. */
@Composable
private fun DrawerHost(
    uiState: NotesUiState,
    roomLabels: List<String>,
    labelDetails: List<Label>,
    onFilterAndClose: (String?) -> Unit,
    onNavigateAndClose: (Screen) -> Unit,
    onOpenEditLabels: () -> Unit
) {
    AppDrawerContent(
        currentScreen = uiState.currentScreen,
        selectedTagFilter = uiState.selectedTagFilter,
        labels = roomLabels,
        labelDetails = labelDetails,
        onSelectNotes = { onFilterAndClose(null) },
        onSelectTag = { onFilterAndClose(it) },
        onOpenEditLabels = onOpenEditLabels,
        onSelectArchive = { onNavigateAndClose(Screen.Archive) },
        onSelectTrash = { onNavigateAndClose(Screen.Trash) },
        onSelectSettings = { onNavigateAndClose(Screen.Settings) }
    )
}

/** The tag-management dialog, shown when the drawer or the editor asks for it. */
@Composable
private fun EditLabelsHost(
    viewModel: NotesViewModel,
    labels: List<Label>,
    showAppearance: Boolean
) {
    LabelManagerDialog(
        labels = labels,
        showAppearance = showAppearance,
        onAddLabel = { name, color, description -> viewModel.addLabel(name, color, description) },
        onUpdateLabel = { old, name, color, description ->
            viewModel.updateLabel(old, name, color, description)
        },
        onDeleteLabel = { viewModel.deleteLabel(it) },
        onDismiss = { viewModel.setEditLabelsDialogVisible(false) }
    )
}

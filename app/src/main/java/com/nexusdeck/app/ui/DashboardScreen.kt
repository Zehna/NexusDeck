package com.nexusdeck.app.ui

import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nexusdeck.app.core.bios.BiosManager
import com.nexusdeck.app.core.engine.EngineManager
import com.nexusdeck.app.core.engine.InAppRomLoader
import com.nexusdeck.app.core.launcher.GameLauncher
import com.nexusdeck.app.core.launcher.LauncherResult
import com.nexusdeck.app.core.model.EngineConfig
import com.nexusdeck.app.core.model.EngineExecutionMode
import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.core.model.GamePlatform
import com.nexusdeck.app.core.model.GameState
import com.nexusdeck.app.core.model.HardwareSpec
import com.nexusdeck.app.core.optimizer.AutoTuningEngine
import com.nexusdeck.app.core.profiler.HardwareProfiler
import com.nexusdeck.app.ui.bios.BiosGuideScreen
import com.nexusdeck.app.ui.browser.NexusWebBrowser
import com.nexusdeck.app.ui.components.BottomNavBar
import com.nexusdeck.app.ui.components.CategoryPillFilter
import com.nexusdeck.app.ui.components.ConsoleFilterTabs
import com.nexusdeck.app.ui.components.EmptyStateView
import com.nexusdeck.app.ui.components.EngineInstallerDialog
import com.nexusdeck.app.ui.components.HeroSpotlightCarousel
import com.nexusdeck.app.ui.components.NexusBottomTab
import com.nexusdeck.app.ui.dashboard.DashboardLibraryFilter
import com.nexusdeck.app.ui.dashboard.DashboardViewModel
import com.nexusdeck.app.ui.dashboard.DashboardViewModelFactory
import com.nexusdeck.app.ui.settings.SettingsScreen
import com.nexusdeck.app.ui.theme.NexusPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * NexusDeck v1.5.0 Dashboard Screen Coordinator.
 * State management, SAF scanning, and filtering are hoisted to [DashboardViewModel]
 * and [DashboardLibraryFilter]; reusable UI cards live in DashboardComponents.kt.
 */
@Composable
fun DashboardScreen(
    hardwareSpec: HardwareSpec,
    modifier: Modifier = Modifier,
    dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModelFactory(LocalContext.current.applicationContext)
    )
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val uiState by dashboardViewModel.uiState.collectAsState()
    val gameStates by dashboardViewModel.gameStates.collectAsState()
    val savedLibraryGames by dashboardViewModel.savedLibraryGames.collectAsState()
    val favoriteIds by dashboardViewModel.favoriteIds.collectAsState()
    val lastPlayedGameId by dashboardViewModel.lastPlayedGameId.collectAsState()
    val autoPlayEvent by dashboardViewModel.autoPlayTrigger.collectAsState()

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) dashboardViewModel.setPendingFolderUri(uri)
    }

    // Collect one-shot status messages from ViewModel
    LaunchedEffect(dashboardViewModel) {
        dashboardViewModel.toastMessages.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun launchGameSmart(
        game: GameItem,
        romPath: String,
        engineConfig: EngineConfig,
        autoTuneActive: Boolean,
        forceExternal: Boolean = false
    ) {
        val canPlayInApp = !forceExternal &&
            game.executionMode == EngineExecutionMode.IN_APP_PLAYABLE &&
            InAppRomLoader.isSupportedRomName(romPath)
        if (canPlayInApp) {
            dashboardViewModel.startInAppSession(
                game = game,
                romPath = romPath,
                engineConfig = engineConfig,
                autoTuneActive = autoTuneActive
            )
            return
        }

        dashboardViewModel.markLastPlayed(game)
        val result = GameLauncher.launchGame(
            context = context,
            game = game,
            romPath = romPath,
            engineConfig = engineConfig,
            autoTuneEnabled = autoTuneActive
        )
        when (result) {
            is LauncherResult.Launched -> {
                dashboardViewModel.selectGameForSheet(null)
                dashboardViewModel.exitInAppSession()
            }
            is LauncherResult.LaunchedWithNotice -> {
                dashboardViewModel.selectGameForSheet(null)
                dashboardViewModel.exitInAppSession()
                Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
            }
            is LauncherResult.EmulatorNotFound -> {
                dashboardViewModel.exitInAppSession()
                dashboardViewModel.setMissingEmulator(
                    result = result,
                    pendingGame = game,
                    pendingLaunchExternal = forceExternal
                )
            }
            is LauncherResult.LaunchError -> {
                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Auto-Play Pipeline: when download & extraction finishes at 100%
    LaunchedEffect(autoPlayEvent) {
        val event = autoPlayEvent ?: return@LaunchedEffect
        dashboardViewModel.consumeAutoPlayTrigger()

        val game = event.game
        val romPath = event.romPath
        dashboardViewModel.markLastPlayed(game)

        val engine = EngineManager.getEngineForGame(game)
        val isInstalled = EngineManager.isEngineInstalled(context, engine)
        val optimalConfig = AutoTuningEngine.generateOptimalConfig(spec = hardwareSpec, game = game)

        if (!BiosManager.isBiosOrFirmwareReady(context, game.platform)) {
            coroutineScope.launch(Dispatchers.IO) {
                BiosManager.ensureBiosReady(context, game.platform)
            }
        }

        val canPlayInApp = game.executionMode == EngineExecutionMode.IN_APP_PLAYABLE &&
            InAppRomLoader.isSupportedRomName(romPath)

        if (canPlayInApp) {
            dashboardViewModel.startInAppSession(
                game = game,
                romPath = romPath,
                engineConfig = optimalConfig,
                autoTuneActive = true
            )
            Toast.makeText(context, "Memutar ${game.title} di NexusDeck Embedded Core...", Toast.LENGTH_SHORT).show()
        } else if (isInstalled) {
            launchGameSmart(game, romPath, optimalConfig, autoTuneActive = true)
        } else {
            dashboardViewModel.setMissingEmulator(
                result = LauncherResult.EmulatorNotFound(
                    emulatorName = engine.name,
                    packageName = engine.primaryPackageName,
                    downloadUrl = engine.downloadUrl,
                    engineInfo = engine
                ),
                pendingGame = game,
                pendingLaunchExternal = true
            )
        }
    }

    // Active In-App Game Player (Landscape Immersive HUD)
    val currentSession = uiState.activeGameSession
    if (currentSession != null) {
        key(currentSession.game.id, currentSession.romPath) {
            InAppGameScreen(
                game = currentSession.game,
                romPath = currentSession.romPath,
                engineConfig = currentSession.engineConfig,
                onExitToDashboard = { dashboardViewModel.exitInAppSession() },
                onLaunchExternalEmulator = {
                    launchGameSmart(
                        game = currentSession.game,
                        romPath = currentSession.romPath,
                        engineConfig = currentSession.engineConfig,
                        autoTuneActive = currentSession.autoTuneActive,
                        forceExternal = true
                    )
                }
            )
        }
        return
    }

    if (uiState.showBiosGuide) {
        BiosGuideScreen(onBack = { dashboardViewModel.setShowBiosGuide(false) })
        return
    }

    val gridState = rememberLazyGridState()
    val installedCount = remember(gameStates) {
        DashboardLibraryFilter.countInstalled(gameStates)
    }
    val libraryGames = remember(savedLibraryGames, gameStates) {
        DashboardLibraryFilter.extractLibraryGames(savedLibraryGames, gameStates)
    }
    val displayedGames = remember(
        uiState.selectedBottomTab,
        uiState.selectedCategoryPill,
        uiState.searchQuery,
        libraryGames,
        favoriteIds
    ) {
        DashboardLibraryFilter.computeDisplayedGames(
            tab = uiState.selectedBottomTab,
            categoryPill = uiState.selectedCategoryPill,
            searchQuery = uiState.searchQuery,
            libraryGames = libraryGames,
            favoriteIds = favoriteIds
        )
    }

    var focusedIndex by remember(uiState.selectedBottomTab, uiState.selectedCategoryPill) {
        mutableIntStateOf(0)
    }
    val focusRequesters = remember(displayedGames) {
        List(displayedGames.size) { FocusRequester() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexusPalette.DeepDarkBlack)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (uiState.selectedGameForSheet == null) {
                            dashboardViewModel.cycleCategoryPill()
                            true
                        } else {
                            false
                        }
                    }
                    KeyEvent.KEYCODE_BUTTON_B,
                    KeyEvent.KEYCODE_ESCAPE -> {
                        when {
                            uiState.missingEmulatorResult != null -> {
                                dashboardViewModel.setMissingEmulator(null)
                                true
                            }
                            uiState.selectedGameForSheet != null -> {
                                dashboardViewModel.selectGameForSheet(null)
                                true
                            }
                            else -> false
                        }
                    }
                    else -> false
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            FullRoidHeader(
                hardwareSpec = hardwareSpec,
                onSettingsClick = { dashboardViewModel.selectTab(NexusBottomTab.SETTINGS) }
            )

            Spacer(modifier = Modifier.height(14.dp))

            when (uiState.selectedBottomTab) {
                NexusBottomTab.SETTINGS -> {
                    SettingsScreen(
                        hardwareSpec = hardwareSpec,
                        installedCount = installedCount,
                        modifier = Modifier.weight(1f)
                    )
                }
                NexusBottomTab.BROWSER -> {
                    NexusWebBrowser(
                        onDownloadIntercepted = { sniffed ->
                            dashboardViewModel.setDetectedDownload(sniffed)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                    if (uiState.selectedBottomTab == NexusBottomTab.HOME) {
                        FullRoidSearchBar(
                            query = uiState.searchQuery,
                            isSearching = false,
                            onQueryChange = { dashboardViewModel.updateSearchQuery(it) },
                            onClear = { dashboardViewModel.updateSearchQuery("") }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ConsoleFilterTabs(
                            selectedFilter = uiState.selectedCategoryPill,
                            onSelectFilter = { dashboardViewModel.selectCategoryPill(it) }
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    } else {
                        SectionTabBanner(
                            tab = uiState.selectedBottomTab,
                            itemCount = displayedGames.size
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (uiState.selectedBottomTab == NexusBottomTab.LIBRARY) {
                        LibraryManagementRow(
                            folderCount = uiState.folderCount,
                            localGameCount = displayedGames.count { it.id.startsWith("local_") },
                            isScanning = uiState.isScanningLibrary,
                            onAddFolder = { folderPicker.launch(null) },
                            onRescan = { dashboardViewModel.rescanLibrary() },
                            onOpenBiosGuide = { dashboardViewModel.setShowBiosGuide(true) }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (displayedGames.isEmpty()) {
                        if (uiState.searchQuery.isNotBlank() || uiState.selectedBottomTab == NexusBottomTab.HOME) {
                            EmptyStateView(
                                searchQuery = uiState.searchQuery,
                                onOpenLibrary = { dashboardViewModel.selectTab(NexusBottomTab.LIBRARY) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            EmptyTabPlaceholder(
                                tab = uiState.selectedBottomTab,
                                onExploreCatalog = {
                                    if (uiState.selectedBottomTab == NexusBottomTab.LIBRARY) {
                                        folderPicker.launch(null)
                                    } else {
                                        dashboardViewModel.selectTab(NexusBottomTab.HOME)
                                        dashboardViewModel.selectCategoryPill(CategoryPillFilter.ALL)
                                        dashboardViewModel.updateSearchQuery("")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 104.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (uiState.selectedBottomTab == NexusBottomTab.HOME &&
                                uiState.searchQuery.isBlank() &&
                                uiState.selectedCategoryPill == CategoryPillFilter.ALL
                            ) {
                                item(
                                    key = "hero_spotlight",
                                    span = { GridItemSpan(2) },
                                    contentType = "hero_spotlight"
                                ) {
                                    val spotlightGames = remember(displayedGames) { displayedGames.take(5) }
                                    HeroSpotlightCarousel(
                                        featuredGames = spotlightGames,
                                        getGameState = { id -> gameStates[id] ?: GameState.NotInstalled },
                                        onGameClick = { game -> dashboardViewModel.selectGameForSheet(game) },
                                        onActionClick = { game ->
                                            val state = gameStates[game.id] ?: GameState.NotInstalled
                                            if (state is GameState.Installed && state.romPath.isNotBlank()) {
                                                val optimal = AutoTuningEngine.generateOptimalConfig(hardwareSpec, game)
                                                launchGameSmart(game, state.romPath, optimal, autoTuneActive = true)
                                            } else {
                                                Toast.makeText(context, "Game masih disiapkan…", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )
                                }
                            }

                            itemsIndexed(
                                items = displayedGames,
                                key = { _, game -> game.id },
                                contentType = { _, _ -> "poster_card" }
                            ) { index, game ->
                                val compatibilityTier = remember(hardwareSpec, game) {
                                    HardwareProfiler.evaluateCompatibility(hardwareSpec, game)
                                }
                                val gameState = gameStates[game.id] ?: GameState.NotInstalled
                                val isFavorite = game.id in favoriteIds
                                val isFocused = focusedIndex == index
                                val focusRequester = focusRequesters.getOrElse(index) { FocusRequester() }

                                PosterGameCard(
                                    game = game,
                                    compatibilityTier = compatibilityTier,
                                    gameState = gameState,
                                    isFavorite = isFavorite,
                                    isFocused = isFocused,
                                    focusRequester = focusRequester,
                                    onFocusChanged = { hasFocus ->
                                        if (hasFocus) focusedIndex = index
                                    },
                                    onToggleFavorite = { dashboardViewModel.toggleFavorite(game) },
                                    onClick = {
                                        focusedIndex = index
                                        dashboardViewModel.selectGameForSheet(game)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        BottomNavBar(
            selectedTab = uiState.selectedBottomTab,
            installedCount = installedCount,
            onSelectTab = { dashboardViewModel.selectTab(it) },
            onQuickResumeClick = {
                val resumeCandidate = DashboardLibraryFilter.findQuickResumeCandidate(
                    lastPlayedGameId = lastPlayedGameId,
                    savedLibraryGames = savedLibraryGames,
                    gameStates = gameStates
                )
                if (resumeCandidate != null) {
                    val romPath = (gameStates[resumeCandidate.id] as? GameState.Installed)?.romPath
                    if (romPath.isNullOrBlank()) {
                        Toast.makeText(context, "File game tidak ditemukan.", Toast.LENGTH_SHORT).show()
                    } else {
                        val optimal = AutoTuningEngine.generateOptimalConfig(hardwareSpec, resumeCandidate)
                        launchGameSmart(resumeCandidate, romPath, optimal, autoTuneActive = true)
                    }
                } else {
                    Toast.makeText(
                        context,
                        "Belum ada game di pustaka. Tambahkan folder di tab Library.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    val activeGame = uiState.selectedGameForSheet
    if (activeGame != null) {
        val activeCompatibility = remember(hardwareSpec, activeGame) {
            HardwareProfiler.evaluateCompatibility(hardwareSpec, activeGame)
        }
        val activeGameState = gameStates[activeGame.id] ?: GameState.NotInstalled
        val isFav = activeGame.id in favoriteIds

        GameDetailBottomSheet(
            game = activeGame,
            hardwareSpec = hardwareSpec,
            compatibilityTier = activeCompatibility,
            gameState = activeGameState,
            isFavorite = isFav,
            onToggleFavorite = { dashboardViewModel.toggleFavorite(activeGame) },
            onInstallClick = {
                dashboardViewModel.installGame(activeGame)
                Toast.makeText(
                    context,
                    "Mengunduh ${activeGame.title} ke /games/${activeGame.platform.name.lowercase()}/...",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onPlayInAppClick = { romPath, engineConfig, autoTuneActive ->
                launchGameSmart(activeGame, romPath, engineConfig, autoTuneActive, forceExternal = false)
            },
            onLaunchExternalClick = { romPath, engineConfig, autoTuneActive ->
                launchGameSmart(activeGame, romPath, engineConfig, autoTuneActive, forceExternal = true)
            },
            onDismiss = { dashboardViewModel.selectGameForSheet(null) }
        )
    }

    val missingEmulator = uiState.missingEmulatorResult
    if (missingEmulator != null) {
        val targetGame = uiState.pendingAutoPlayGame ?: uiState.selectedGameForSheet ?: uiState.activeGameSession?.game
        val shouldForceExternal = uiState.pendingLaunchExternal
        val engineInfo = missingEmulator.engineInfo
            ?: targetGame?.let { EngineManager.getEngineForGame(it) }
            ?: EngineManager.ppssppEngine
        EngineInstallerDialog(
            engineInfo = engineInfo,
            gameTitle = targetGame?.title ?: missingEmulator.emulatorName,
            onDismiss = { dashboardViewModel.setMissingEmulator(null) },
            onLaunchAfterInstall = {
                dashboardViewModel.setMissingEmulator(null)
                targetGame?.let { game ->
                    val state = dashboardViewModel.getStateForGame(game.id)
                    val romPath = (state as? GameState.Installed)?.romPath ?: ""
                    if (romPath.isNotBlank()) {
                        val optimalConfig = AutoTuningEngine.generateOptimalConfig(spec = hardwareSpec, game = game)
                        launchGameSmart(
                            game = game,
                            romPath = romPath,
                            engineConfig = optimalConfig,
                            autoTuneActive = true,
                            forceExternal = shouldForceExternal
                        )
                    }
                }
            }
        )
    }

    val detectedDownload = uiState.detectedDownloadForDialog
    if (detectedDownload != null) {
        SniffedGameDownloadDialog(
            sniffed = detectedDownload,
            onConfirm = {
                val gameItem = detectedDownload.toGameItem()
                dashboardViewModel.installGame(gameItem)
                Toast.makeText(
                    context,
                    "Game terdeteksi ditambahkan ke Library: ${gameItem.title}",
                    Toast.LENGTH_SHORT
                ).show()
                dashboardViewModel.setDetectedDownload(null)
                dashboardViewModel.selectTab(NexusBottomTab.LIBRARY)
            },
            onDismiss = { dashboardViewModel.setDetectedDownload(null) }
        )
    }

    val pickedFolder = uiState.pendingFolderUri
    if (pickedFolder != null) {
        AlertDialog(
            onDismissRequest = { dashboardViewModel.setPendingFolderUri(null) },
            title = { Text(text = "Folder ini berisi game sistem apa?") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Pilih sistem untuk folder ini. Hanya file dengan ekstensi " +
                            "sistem tersebut yang dipindai (mis. .chd/.cue untuk PS1).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    GamePlatform.entries.forEach { platform ->
                        Button(
                            onClick = { dashboardViewModel.addFolderAndRescan(pickedFolder, platform) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Text(text = platform.displayName)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { dashboardViewModel.setPendingFolderUri(null) }) {
                    Text(text = "Batal")
                }
            }
        )
    }
}

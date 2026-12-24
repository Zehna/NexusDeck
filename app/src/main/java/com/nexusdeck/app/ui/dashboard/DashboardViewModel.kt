package com.nexusdeck.app.ui.dashboard

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nexusdeck.app.core.downloader.SniffedDownload
import com.nexusdeck.app.core.launcher.LauncherResult
import com.nexusdeck.app.core.library.GameLibraryRules
import com.nexusdeck.app.core.library.GameLibraryScanner
import com.nexusdeck.app.core.library.LibraryFolderStore
import com.nexusdeck.app.core.manager.AutoPlayEvent
import com.nexusdeck.app.core.manager.GameInstallManager
import com.nexusdeck.app.core.model.EngineConfig
import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.core.model.GamePlatform
import com.nexusdeck.app.core.model.GameState
import com.nexusdeck.app.ui.components.CategoryPillFilter
import com.nexusdeck.app.ui.components.NexusBottomTab
import com.nexusdeck.app.ui.components.nextCategoryFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for DashboardScreen (v1.5.0 architecture upgrade).
 * Hoists navigation, filter, SAF scanning, active game session, and dialog state
 * out of the Composable so state survives configuration changes cleanly.
 */
class DashboardViewModel(
    private val appContext: Context
) : ViewModel() {

    private val installManager = GameInstallManager(appContext, viewModelScope)
    private val libraryFolderStore = LibraryFolderStore(appContext)

    private val _uiState = MutableStateFlow(
        DashboardUiState(folderCount = libraryFolderStore.allFolders().size)
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    @Volatile
    private var pendingRescanAfterCurrent: Boolean = false

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    val gameStates: StateFlow<Map<String, GameState>> = installManager.gameStates
    val savedLibraryGames: StateFlow<Map<String, GameItem>> = installManager.savedLibraryGames
    val favoriteIds: StateFlow<Set<String>> = installManager.favoriteIds
    val lastPlayedGameId: StateFlow<String?> = installManager.lastPlayedGameId
    val autoPlayTrigger: StateFlow<AutoPlayEvent?> = installManager.autoPlayTrigger

    fun folderCount(): Int = _uiState.value.folderCount

    fun getStateForGame(gameId: String): GameState = installManager.getStateForGame(gameId)

    fun selectTab(tab: NexusBottomTab) {
        _uiState.update { it.copy(selectedBottomTab = tab) }
        if (tab == NexusBottomTab.LIBRARY &&
            !_uiState.value.libraryScannedOnce &&
            libraryFolderStore.allFolders().isNotEmpty()
        ) {
            rescanLibrary()
        }
    }

    fun selectCategoryPill(pill: CategoryPillFilter) {
        _uiState.update { it.copy(selectedCategoryPill = pill) }
    }

    fun cycleCategoryPill() {
        _uiState.update { it.copy(selectedCategoryPill = nextCategoryFilter(it.selectedCategoryPill)) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setShowBiosGuide(show: Boolean) {
        _uiState.update { it.copy(showBiosGuide = show) }
    }

    fun setPendingFolderUri(uri: Uri?) {
        _uiState.update { it.copy(pendingFolderUri = uri) }
    }

    fun selectGameForSheet(game: GameItem?) {
        _uiState.update { it.copy(selectedGameForSheet = game) }
    }

    fun startInAppSession(
        game: GameItem,
        romPath: String,
        engineConfig: EngineConfig,
        autoTuneActive: Boolean
    ) {
        installManager.markLastPlayed(game)
        _uiState.update {
            it.copy(
                selectedGameForSheet = null,
                pendingAutoPlayGame = null,
                pendingLaunchExternal = false,
                activeGameSession = ActiveGameSession(
                    game = game,
                    romPath = romPath,
                    engineConfig = engineConfig,
                    autoTuneActive = autoTuneActive
                )
            )
        }
    }

    fun exitInAppSession() {
        _uiState.update { it.copy(activeGameSession = null) }
    }

    fun setMissingEmulator(
        result: LauncherResult.EmulatorNotFound?,
        pendingGame: GameItem? = null,
        pendingLaunchExternal: Boolean = false
    ) {
        _uiState.update {
            it.copy(
                missingEmulatorResult = result,
                pendingAutoPlayGame = pendingGame ?: if (result == null) null else it.pendingAutoPlayGame,
                pendingLaunchExternal = if (result == null) false else pendingLaunchExternal
            )
        }
    }

    fun setDetectedDownload(download: SniffedDownload?) {
        _uiState.update { it.copy(detectedDownloadForDialog = download) }
    }

    fun toggleFavorite(game: GameItem) {
        installManager.toggleFavorite(game)
    }

    fun installGame(game: GameItem) {
        installManager.installGame(game)
    }

    fun markLastPlayed(game: GameItem) {
        installManager.markLastPlayed(game)
    }

    fun consumeAutoPlayTrigger() {
        installManager.consumeAutoPlayTrigger()
    }

    fun addFolderAndRescan(folderUri: Uri, platform: GamePlatform) {
        libraryFolderStore.addFolder(folderUri, platform)
        val count = libraryFolderStore.allFolders().size
        _uiState.update { it.copy(pendingFolderUri = null, folderCount = count) }
        if (_uiState.value.isScanningLibrary) {
            pendingRescanAfterCurrent = true
        } else {
            rescanLibrary()
        }
    }

    fun rescanLibrary() {
        val folders = libraryFolderStore.allFolders()
        _uiState.update { it.copy(folderCount = folders.size) }
        if (folders.isEmpty()) {
            _toastMessages.tryEmit("Belum ada folder pustaka. Ketuk Tambah Folder dulu.")
            return
        }
        if (_uiState.value.isScanningLibrary) return

        _uiState.update { it.copy(isScanningLibrary = true) }
        viewModelScope.launch(Dispatchers.IO) {
            var foundTotal = 0
            var skippedTotal = 0
            var prunedTotal = 0

            folders.forEach { (folderUriString, platform) ->
                val treeUri = Uri.parse(folderUriString)
                val result = GameLibraryScanner.scanFolder(appContext, treeUri, platform)
                val newUris = result.files.map { it.contentUri }.toSet()

                val staleIds = libraryFolderStore.gameIdsForFolder(folderUriString).filter { id ->
                    val state = installManager.getStateForGame(id)
                    val uri = (state as? GameState.Installed)?.romPath
                    uri == null || uri !in newUris
                }
                staleIds.forEach { id ->
                    installManager.removeLocalGame(id)
                    libraryFolderStore.forgetGame(id)
                }
                prunedTotal += staleIds.size

                val items = result.files.map { file ->
                    GameLibraryRules.toGameItem(file) to file.contentUri
                }
                installManager.registerLocalFiles(items)
                items.forEach { (game, _) ->
                    libraryFolderStore.recordGameFolder(game.id, folderUriString)
                }
                foundTotal += result.files.size
                skippedTotal += result.skippedCount
            }

            val message = buildString {
                append("Pustaka diperbarui: $foundTotal game")
                if (skippedTotal > 0) append(", $skippedTotal file dilewati (format tidak dikenal)")
                if (prunedTotal > 0) append(", $prunedTotal game dihapus (file tidak ada)")
            }

            _uiState.update {
                it.copy(
                    libraryScannedOnce = true,
                    isScanningLibrary = false,
                    folderCount = libraryFolderStore.allFolders().size
                )
            }
            _toastMessages.tryEmit(message)

            if (pendingRescanAfterCurrent) {
                pendingRescanAfterCurrent = false
                rescanLibrary()
            }
        }
    }
}

class DashboardViewModelFactory(
    private val appContext: Context
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
            return DashboardViewModel(appContext.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

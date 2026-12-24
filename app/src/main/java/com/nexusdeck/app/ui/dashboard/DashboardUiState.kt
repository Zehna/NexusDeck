package com.nexusdeck.app.ui.dashboard

import android.net.Uri
import com.nexusdeck.app.core.downloader.SniffedDownload
import com.nexusdeck.app.core.launcher.LauncherResult
import com.nexusdeck.app.core.model.EngineConfig
import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.core.model.GameState
import com.nexusdeck.app.ui.components.CategoryPillFilter
import com.nexusdeck.app.ui.components.NexusBottomTab

data class ActiveGameSession(
    val game: GameItem,
    val romPath: String,
    val engineConfig: EngineConfig,
    val autoTuneActive: Boolean
)

data class DashboardUiState(
    val selectedBottomTab: NexusBottomTab = NexusBottomTab.HOME,
    val selectedCategoryPill: CategoryPillFilter = CategoryPillFilter.ALL,
    val searchQuery: String = "",
    val isScanningLibrary: Boolean = false,
    val libraryScannedOnce: Boolean = false,
    val pendingFolderUri: Uri? = null,
    val showBiosGuide: Boolean = false,
    val selectedGameForSheet: GameItem? = null,
    val activeGameSession: ActiveGameSession? = null,
    val missingEmulatorResult: LauncherResult.EmulatorNotFound? = null,
    val detectedDownloadForDialog: SniffedDownload? = null,
    val pendingAutoPlayGame: GameItem? = null,
    val pendingLaunchExternal: Boolean = false,
    val folderCount: Int = 0
)

/**
 * Pure, JVM-testable library filtering and quick-resume selection rules
 * extracted from the monolithic DashboardScreen Composable in v1.5.0.
 */
object DashboardLibraryFilter {

    fun extractLibraryGames(
        savedLibraryGames: Map<String, GameItem>,
        gameStates: Map<String, GameState>
    ): List<GameItem> {
        return savedLibraryGames.values.filter { game ->
            val st = gameStates[game.id]
            st is GameState.Installed || st is GameState.Downloading || st is GameState.Extracting
        }
    }

    fun countInstalled(gameStates: Map<String, GameState>): Int {
        return gameStates.values.count { it is GameState.Installed }
    }

    fun computeDisplayedGames(
        tab: NexusBottomTab,
        categoryPill: CategoryPillFilter,
        searchQuery: String,
        libraryGames: List<GameItem>,
        favoriteIds: Set<String>
    ): List<GameItem> {
        return when (tab) {
            NexusBottomTab.HOME -> {
                libraryGames.filter { game ->
                    val matchesQuery = searchQuery.isBlank() ||
                        game.title.contains(searchQuery, ignoreCase = true)
                    val matchesPill = when {
                        categoryPill.isFavoritesOnly -> game.id in favoriteIds
                        categoryPill.platform != null -> game.platform == categoryPill.platform
                        else -> true
                    }
                    matchesQuery && matchesPill
                }
            }
            NexusBottomTab.FAVORITES -> libraryGames.filter { it.id in favoriteIds }
            NexusBottomTab.LIBRARY -> libraryGames
            NexusBottomTab.BROWSER,
            NexusBottomTab.SETTINGS -> emptyList()
        }
    }

    fun findQuickResumeCandidate(
        lastPlayedGameId: String?,
        savedLibraryGames: Map<String, GameItem>,
        gameStates: Map<String, GameState>
    ): GameItem? {
        return lastPlayedGameId
            ?.let { savedLibraryGames[it] }
            ?.takeIf { gameStates[it.id] is GameState.Installed }
            ?: savedLibraryGames.values.firstOrNull { gameStates[it.id] is GameState.Installed }
    }
}

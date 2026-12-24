package com.nexusdeck.app

import com.nexusdeck.app.core.model.GameItem
import com.nexusdeck.app.core.model.GamePlatform
import com.nexusdeck.app.core.model.GameState
import com.nexusdeck.app.core.model.TargetEmulator
import com.nexusdeck.app.ui.components.CategoryPillFilter
import com.nexusdeck.app.ui.components.NexusBottomTab
import com.nexusdeck.app.ui.dashboard.DashboardLibraryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for DashboardLibraryFilter (extracted from DashboardScreen in v1.5.0).
 */
class DashboardFilterAndStateTest {

    private val gbaGame = GameItem(
        id = "local_gba_1",
        title = "Pokemon Emerald",
        platform = GamePlatform.NINTENDO,
        coverUrl = "",
        minRamGb = 2,
        recommendedSocKeywords = emptyList(),
        targetEmulator = TargetEmulator.Lemuroid
    )

    private val pspGame = GameItem(
        id = "local_psp_1",
        title = "God of War: Chains of Olympus",
        platform = GamePlatform.PSP,
        coverUrl = "",
        minRamGb = 3,
        recommendedSocKeywords = emptyList(),
        targetEmulator = TargetEmulator.PPSSPP
    )

    private val notInstalledGame = GameItem(
        id = "remote_ps2_1",
        title = "Shadow of the Colossus",
        platform = GamePlatform.PS2,
        coverUrl = "",
        minRamGb = 4,
        recommendedSocKeywords = emptyList(),
        targetEmulator = TargetEmulator.ARMSX2
    )

    private val savedGames = mapOf(
        gbaGame.id to gbaGame,
        pspGame.id to pspGame,
        notInstalledGame.id to notInstalledGame
    )

    private val states = mapOf<String, GameState>(
        gbaGame.id to GameState.Installed("content://roms/emerald.gba"),
        pspGame.id to GameState.Installed("content://roms/gow.iso"),
        notInstalledGame.id to GameState.NotInstalled
    )

    @Test
    fun testExtractLibraryGames_onlyReturnsActiveOrInstalledGames() {
        val extracted = DashboardLibraryFilter.extractLibraryGames(savedGames, states)
        assertEquals(2, extracted.size)
        assertEquals(2, DashboardLibraryFilter.countInstalled(states))
    }

    @Test
    fun testComputeDisplayedGames_filtersBySearchPlatformAndFavorites() {
        val library = DashboardLibraryFilter.extractLibraryGames(savedGames, states)
        val favs = setOf(gbaGame.id)

        val homeSearch = DashboardLibraryFilter.computeDisplayedGames(
            tab = NexusBottomTab.HOME,
            categoryPill = CategoryPillFilter.ALL,
            searchQuery = "emerald",
            libraryGames = library,
            favoriteIds = favs
        )
        assertEquals(listOf(gbaGame), homeSearch)

        val pspOnly = DashboardLibraryFilter.computeDisplayedGames(
            tab = NexusBottomTab.HOME,
            categoryPill = CategoryPillFilter.PSP,
            searchQuery = "",
            libraryGames = library,
            favoriteIds = favs
        )
        assertEquals(listOf(pspGame), pspOnly)

        val favTab = DashboardLibraryFilter.computeDisplayedGames(
            tab = NexusBottomTab.FAVORITES,
            categoryPill = CategoryPillFilter.ALL,
            searchQuery = "",
            libraryGames = library,
            favoriteIds = favs
        )
        assertEquals(listOf(gbaGame), favTab)

        val settingsTab = DashboardLibraryFilter.computeDisplayedGames(
            tab = NexusBottomTab.SETTINGS,
            categoryPill = CategoryPillFilter.ALL,
            searchQuery = "",
            libraryGames = library,
            favoriteIds = favs
        )
        assertEquals(emptyList<GameItem>(), settingsTab)
    }

    @Test
    fun testFindQuickResumeCandidate_prefersLastPlayedWhenInstalled() {
        val preferred = DashboardLibraryFilter.findQuickResumeCandidate(
            lastPlayedGameId = pspGame.id,
            savedLibraryGames = savedGames,
            gameStates = states
        )
        assertEquals(pspGame, preferred)

        val fallback = DashboardLibraryFilter.findQuickResumeCandidate(
            lastPlayedGameId = notInstalledGame.id,
            savedLibraryGames = savedGames,
            gameStates = states
        )
        assertEquals(gbaGame, fallback)

        val none = DashboardLibraryFilter.findQuickResumeCandidate(
            lastPlayedGameId = null,
            savedLibraryGames = savedGames,
            gameStates = mapOf(notInstalledGame.id to GameState.NotInstalled)
        )
        assertNull(none)
    }
}

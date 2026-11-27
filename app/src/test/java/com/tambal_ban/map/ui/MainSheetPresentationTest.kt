package com.tambal_ban.map.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Guest reachability contract: Lihat Semua must survive empty results and errors without GPS or login. */
class MainSheetPresentationTest {
    private fun state(
        isLoading: Boolean,
        hasError: Boolean,
        workshopCount: Int,
        isSearching: Boolean,
        previous: MainSheetState = MainSheetState.COLLAPSED
    ): MainSheetState = mainSheetTargetState(previous, isLoading, hasError, workshopCount, isSearching)

    @Test fun `sheet stays visible with no nearby rows and no location`() {
        assertEquals(MainSheetState.COLLAPSED, state(isLoading = false, hasError = false, workshopCount = 0, isSearching = false))
    }

    @Test fun `sheet stays visible when the request fails with no results`() {
        assertEquals(MainSheetState.COLLAPSED, state(isLoading = false, hasError = true, workshopCount = 0, isSearching = false))
    }

    @Test fun `sheet does not stay hidden through a retry loading after empty or error`() {
        assertEquals(
            MainSheetState.COLLAPSED,
            state(isLoading = true, hasError = false, workshopCount = 0, isSearching = false, previous = MainSheetState.HIDDEN)
        )
    }

    @Test fun `sheet stays visible when searching finds no match`() {
        assertEquals(MainSheetState.COLLAPSED, state(isLoading = false, hasError = false, workshopCount = 0, isSearching = true))
    }

    @Test fun `sheet stays visible with results`() {
        assertEquals(MainSheetState.COLLAPSED, state(isLoading = false, hasError = false, workshopCount = 3, isSearching = false))
    }
}

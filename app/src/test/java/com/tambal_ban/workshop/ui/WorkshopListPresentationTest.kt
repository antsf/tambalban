package com.tambal_ban.workshop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Public discovery contract: loading, no matches and failures must not become a blank screen. */
class WorkshopListPresentationTest {
    @Test fun `loading wins over old error and empty data`() {
        assertEquals(WorkshopListContent.LOADING, content(loading = true, error = true))
    }

    @Test fun `empty response becomes empty state when loading ends without another list emission`() {
        assertEquals(WorkshopListContent.LOADING, content(loading = true))
        assertEquals(WorkshopListContent.EMPTY, content())
    }

    @Test fun `search with zero matches offers clear search instead of claiming no nearby workshops`() {
        assertEquals(WorkshopListContent.SEARCH_EMPTY, content(query = "Bandung"))
        // The existing request pipeline dispatches every nonempty query, including spaces.
        assertEquals(WorkshopListContent.SEARCH_EMPTY, content(query = "   "))
    }

    @Test fun `failed first page is recoverable error not empty results`() {
        assertEquals(WorkshopListContent.ERROR, content(error = true, query = "Bandung"))
    }

    @Test fun `pagination error preserves loaded workshops`() {
        assertEquals(WorkshopListContent.RESULTS, content(items = true, error = true))
    }

    @Test fun `retry retains search while clear search is only offered for no matches`() {
        assertEquals(WorkshopListRecovery.RETRY, WorkshopListContent.ERROR.recovery)
        assertEquals(WorkshopListRecovery.CLEAR_SEARCH, WorkshopListContent.SEARCH_EMPTY.recovery)
        assertEquals(WorkshopListRecovery.RETRY, WorkshopListContent.EMPTY.recovery)
        assertEquals(null, WorkshopListContent.LOADING.recovery)
        assertEquals(null, WorkshopListContent.RESULTS.recovery)
    }

    @Test fun `motion is off when system duration scale is zero or invalid`() {
        assertFalse(discoveryMotionEnabled(0f))
        assertFalse(discoveryMotionEnabled(-1f))
        assertFalse(discoveryMotionEnabled(Float.NaN))
        assertFalse(discoveryMotionEnabled(Float.POSITIVE_INFINITY))
        assertTrue(discoveryMotionEnabled(0.5f))
        assertTrue(discoveryMotionEnabled(1f))
    }

    @Test fun `reveal only happens when loading resolves not on scrolling or pagination`() {
        assertTrue(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.RESULTS, 1f, isResumed = true))
        assertTrue(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.ERROR, 1f, isResumed = true))
        assertFalse(shouldRevealDiscovery(WorkshopListContent.RESULTS, WorkshopListContent.RESULTS, 1f, isResumed = true))
        assertFalse(shouldRevealDiscovery(null, WorkshopListContent.EMPTY, 1f, isResumed = true))
        assertFalse(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.RESULTS, 0f, isResumed = true))
    }

    @Test fun `completion while paused stays readable and does not replay reveal on resume`() {
        assertFalse(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.RESULTS, 1f, isResumed = false))
        assertFalse(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.ERROR, 1f, isResumed = false))
        assertFalse(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.SEARCH_EMPTY, 1f, isResumed = false))
        assertFalse(shouldRevealDiscovery(WorkshopListContent.RESULTS, WorkshopListContent.RESULTS, 1f, isResumed = true))
        assertTrue(shouldRevealDiscovery(WorkshopListContent.LOADING, WorkshopListContent.RESULTS, 1f, isResumed = true))
    }

    private fun content(
        loading: Boolean = false,
        items: Boolean = false,
        error: Boolean = false,
        query: String = ""
    ) = workshopListContent(loading, items, error, query)
}

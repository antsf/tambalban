package com.tambal_ban.map.viewmodel

import android.location.Location
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.auth.data.Profile
import com.tambal_ban.auth.data.ProfileRepository
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()
    private val workshopRepo = mockk<WorkshopRepository>()
    private val profileRepo = mockk<ProfileRepository>()
    private val authRepo = mockk<AuthRepository>()
    private val locationService = mockk<LocationService>(relaxed = true)
    private val app = mockk<TambalBanApp>()
    private lateinit var viewModel: MainViewModel

    private fun mockWorkshop(id: String = "ws-1") = Workshop(
        id = id,
        name = "Tambal Ban Jaya",
        lat = -6.2,
        lon = 106.8,
        phone = null,
        address = "Jl. Test"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(LocationService)
        every { app.workshopRepository } returns workshopRepo
        every { app.profileRepository } returns profileRepo
        every { app.authRepository } returns authRepo
        every { authRepo.isLoggedIn() } returns false
        every { authRepo.getUserId() } returns null
        every { LocationService.getInstance(app) } returns locationService
        every { locationService.location } returns mockk(relaxed = true)
        viewModel = MainViewModel(app)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(LocationService)
    }

    @Test
    fun `fetchNearbyWorkshops success updates workshops LiveData`() = runTest {
        val workshops = listOf(mockWorkshop())
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns workshops

        viewModel.fetchNearbyWorkshops(-6.2, 106.8)
        advanceUntilIdle()

        assertEquals(workshops, viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchNearbyWorkshops exception sets error and loading false`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } throws
            Exception("Network error")

        viewModel.fetchNearbyWorkshops(-6.2, 106.8)
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value!!)
        assertEquals("Network error", viewModel.error.value)
    }

    @Test
    fun `fetchNearbyWorkshops sets loading false after completion`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns emptyList()

        viewModel.fetchNearbyWorkshops(-6.2, 106.8)
        advanceUntilIdle()

        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchNearbyWorkshops sets sheetTitle to default`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns emptyList()

        viewModel.fetchNearbyWorkshops(-6.2, 106.8)
        advanceUntilIdle()

        assertEquals("Tambal Ban Terdekat", viewModel.sheetTitle.value)
    }

    @Test
    fun `searchWorkshops success updates workshops and sheetTitle`() = runTest {
        val workshops = listOf(mockWorkshop())
        coEvery { workshopRepo.searchWorkshops(any(), any(), any(), any()) } returns workshops

        viewModel.searchWorkshops("jaya")
        advanceUntilIdle()

        assertEquals(workshops, viewModel.workshops.value)
        assertEquals("Hasil Pencarian", viewModel.sheetTitle.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchUserProfile not logged in sets userProfile null`() = runTest {
        every { authRepo.isLoggedIn() } returns false

        viewModel.fetchUserProfile()
        advanceUntilIdle()

        assertNull(viewModel.userProfile.value)
    }

    @Test
    fun `fetchUserProfile logged in success updates userProfile`() = runTest {
        val profile = Profile(id = "u1", fullName = "Budi", email = "budi@example.com")
        every { authRepo.isLoggedIn() } returns true
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.getProfile("u1") } returns Result.success(profile)

        viewModel.fetchUserProfile()
        advanceUntilIdle()

        assertEquals(profile, viewModel.userProfile.value)
    }

    @Test
    fun `fetchUserProfile no userId returns null profile`() = runTest {
        every { authRepo.isLoggedIn() } returns true
        every { authRepo.getUserId() } returns null

        viewModel.fetchUserProfile()
        advanceUntilIdle()

        assertNull(viewModel.userProfile.value)
    }

    @Test
    fun `latest search owns rows after late old search or nearby success`() = runTest {
        val observedRows = mutableListOf<List<Workshop>?>()
        val newRows = listOf(mockWorkshop("new"))
        for (oldIsNearby in listOf(false, true)) {
            val oldResponse = CompletableDeferred<List<Workshop>>()
            val newResponse = CompletableDeferred<List<Workshop>>()
            val oldRows = listOf(mockWorkshop("old"))
            coEvery { workshopRepo.searchWorkshops("old", any(), any(), any()) } coAnswers {
                withContext(NonCancellable) { oldResponse.await() }
            }
            coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } coAnswers {
                withContext(NonCancellable) { oldResponse.await() }
            }
            coEvery { workshopRepo.searchWorkshops("new", any(), any(), any()) } coAnswers { newResponse.await() }

            try {
                if (oldIsNearby) viewModel.fetchNearbyWorkshops(-6.2, 106.8) else viewModel.searchWorkshops("old")
                runCurrent()
                viewModel.searchWorkshops("new")
                runCurrent()
                newResponse.complete(newRows)
                runCurrent()
                assertEquals(newRows, viewModel.workshops.value)

                oldResponse.complete(oldRows)
                runCurrent()

                observedRows.add(viewModel.workshops.value)
                assertEquals("Hasil Pencarian", viewModel.sheetTitle.value)
            } finally {
                oldResponse.complete(oldRows)
                newResponse.complete(newRows)
                runCurrent()
            }
        }
        assertEquals(
            "Late old search and nearby completions must both preserve the selected search",
            listOf(newRows, newRows),
            observedRows
        )
    }

    @Test
    fun `old search failure cannot clear newer loading or publish an error`() = runTest {
        val oldResponse = CompletableDeferred<List<Workshop>>()
        val newResponse = CompletableDeferred<List<Workshop>>()
        val newRows = listOf(mockWorkshop("new"))
        coEvery { workshopRepo.searchWorkshops("old", any(), any(), any()) } coAnswers {
            withContext(NonCancellable) { oldResponse.await() }
        }
        coEvery { workshopRepo.searchWorkshops("new", any(), any(), any()) } coAnswers { newResponse.await() }

        try {
            viewModel.searchWorkshops("old")
            runCurrent()
            viewModel.searchWorkshops("new")
            runCurrent()
            assertEquals(true, viewModel.isLoading.value)
            assertNull(viewModel.error.value)

            oldResponse.completeExceptionally(java.io.IOException("Old request failed"))
            runCurrent()

            assertEquals(
                "Only the pending newer request owns loading and error",
                listOf(true, null),
                listOf(viewModel.isLoading.value, viewModel.error.value)
            )
            newResponse.complete(newRows)
            runCurrent()
            assertEquals(newRows, viewModel.workshops.value)
            assertNull(viewModel.error.value)
            assertFalse(viewModel.isLoading.value!!)
        } finally {
            oldResponse.complete(emptyList())
            newResponse.complete(newRows)
            runCurrent()
        }
    }

    @Test
    fun `suggestions ignore late old text response without changing full search rows`() = runTest {
        val oldResponse = CompletableDeferred<List<Workshop>>()
        val newResponse = CompletableDeferred<List<Workshop>>()
        val fullRows = listOf(mockWorkshop("full"))
        val newSuggestions = listOf(mockWorkshop("new-suggestion"))
        coEvery { workshopRepo.searchWorkshops("full", any(), any(), any()) } returns fullRows
        coEvery { workshopRepo.searchWorkshops("old", any(), any(), any()) } coAnswers {
            withContext(NonCancellable) { oldResponse.await() }
        }
        coEvery { workshopRepo.searchWorkshops("new", any(), any(), any()) } coAnswers { newResponse.await() }

        try {
            viewModel.searchWorkshops("full")
            runCurrent()
            viewModel.onSearchTextChanged("old")
            runCurrent()
            advanceTimeBy(300)
            runCurrent()
            viewModel.onSearchTextChanged("new")
            runCurrent()
            advanceTimeBy(300)
            runCurrent()
            newResponse.complete(newSuggestions)
            runCurrent()
            assertEquals(newSuggestions, viewModel.searchSuggestions.value)

            oldResponse.complete(listOf(mockWorkshop("old-suggestion")))
            runCurrent()

            assertEquals(newSuggestions, viewModel.searchSuggestions.value)
            assertEquals(fullRows, viewModel.workshops.value)
        } finally {
            oldResponse.complete(emptyList())
            newResponse.complete(newSuggestions)
            runCurrent()
        }
    }

    @Test
    fun `clearing text invalidates pending suggestions and retyping same query searches again`() = runTest {
        val oldResponse = CompletableDeferred<List<Workshop>>()
        val freshResponse = CompletableDeferred<List<Workshop>>()
        val freshSuggestions = listOf(mockWorkshop("fresh"))
        var requests = 0
        coEvery { workshopRepo.searchWorkshops("jaya", any(), any(), any()) } coAnswers {
            requests++
            if (requests == 1) withContext(NonCancellable) { oldResponse.await() } else freshResponse.await()
        }

        try {
            viewModel.onSearchTextChanged("jaya")
            runCurrent()
            advanceTimeBy(300)
            runCurrent()
            assertEquals(1, requests)

            viewModel.onSearchTextChanged("")
            runCurrent()
            oldResponse.complete(listOf(mockWorkshop("stale")))
            runCurrent()
            val clearedSuggestionsStayedEmpty = viewModel.searchSuggestions.value.isNullOrEmpty()
            advanceTimeBy(300)
            runCurrent()

            viewModel.onSearchTextChanged("jaya")
            runCurrent()
            advanceTimeBy(300)
            runCurrent()
            freshResponse.complete(freshSuggestions)
            runCurrent()

            assertEquals(
                "Clearing must reject late suggestions and reset query deduplication",
                listOf(true, 2, freshSuggestions),
                listOf(clearedSuggestionsStayedEmpty, requests, viewModel.searchSuggestions.value)
            )
        } finally {
            oldResponse.complete(emptyList())
            freshResponse.complete(freshSuggestions)
            runCurrent()
        }
    }

    @Test
    fun `default nearby radius is three thousand meters`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns listOf(mockWorkshop())

        viewModel.fetchNearbyWorkshops(-6.2, 106.8)
        runCurrent()

        coVerify(exactly = 1) { workshopRepo.getNearbyWorkshops(-6.2, 106.8, 3000, app, null, null) }
    }

    private fun gpsLocation(): Location = mockk {
        every { latitude } returns -6.2
        every { longitude } returns 106.8
    }

    @Test
    fun `GPS during pending search preserves search ownership and loading`() = runTest {
        val searchResponse = CompletableDeferred<List<Workshop>>()
        val searchedRows = listOf(mockWorkshop("searched"))
        val nearbyRows = listOf(mockWorkshop("nearby"))
        coEvery { workshopRepo.searchWorkshops("jaya", any(), any(), any()) } coAnswers { searchResponse.await() }
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns nearbyRows

        try {
            viewModel.searchWorkshops("jaya")
            runCurrent()
            assertTrue(viewModel.workshops.value.isNullOrEmpty())
            assertEquals(true, viewModel.isLoading.value)

            viewModel.onLocationUpdated(gpsLocation())
            runCurrent()
            val stateAfterGps = listOf(
                viewModel.workshops.value.orEmpty(), viewModel.isLoading.value,
                viewModel.sheetTitle.value, viewModel.searchQuery.value
            )
            searchResponse.complete(searchedRows)
            runCurrent()

            coVerify(exactly = 0) { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) }
            assertEquals(listOf(emptyList<Workshop>(), true, "Hasil Pencarian", "jaya"), stateAfterGps)
            assertEquals(searchedRows, viewModel.workshops.value)
            assertEquals("jaya", viewModel.searchQuery.value)
            assertEquals("Hasil Pencarian", viewModel.sheetTitle.value)
            assertFalse(viewModel.isLoading.value!!)
        } finally {
            searchResponse.complete(searchedRows)
            runCurrent()
        }
    }

    @Test
    fun `GPS after empty search does not switch to nearby`() = runTest {
        coEvery { workshopRepo.searchWorkshops("jaya", any(), any(), any()) } returns emptyList()
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns
            listOf(mockWorkshop("nearby"))

        viewModel.searchWorkshops("jaya")
        runCurrent()
        assertEquals(emptyList<Workshop>(), viewModel.workshops.value)

        viewModel.onLocationUpdated(gpsLocation())
        runCurrent()

        coVerify(exactly = 0) { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) }
        assertEquals(emptyList<Workshop>(), viewModel.workshops.value)
        assertEquals("jaya", viewModel.searchQuery.value)
        assertEquals("Hasil Pencarian", viewModel.sheetTitle.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `clearing search without location rejects late completion and restores GPS nearby intent`() = runTest {
        val observations = mutableListOf<List<Any?>>()
        val expectedStates = mutableListOf<List<Any?>>()
        val nearbyCallCounts = mutableListOf<Int>()

        fun state(): List<Any?> = listOf(
            viewModel.workshops.value.orEmpty(),
            viewModel.error.value,
            viewModel.isLoading.value == true,
            viewModel.searchQuery.value.orEmpty(),
            viewModel.sheetTitle.value
        )

        for (lateFailure in listOf(false, true)) {
            viewModel = MainViewModel(app)
            val searchResponse = CompletableDeferred<List<Workshop>>()
            val nearbyRows = listOf(mockWorkshop("nearby-$lateFailure"))
            val blankNearbyState = listOf(emptyList<Workshop>(), null, false, "", "Tambal Ban Terdekat")
            val populatedNearbyState = listOf(nearbyRows, null, false, "", "Tambal Ban Terdekat")
            var nearbyCalls = 0
            coEvery { workshopRepo.searchWorkshops("old", any(), any(), any()) } coAnswers { searchResponse.await() }
            coEvery { workshopRepo.searchWorkshops("with-location", any(), any(), any()) } returns
                listOf(mockWorkshop("located-search"))
            coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } coAnswers {
                nearbyCalls++
                nearbyRows
            }

            try {
                assertNull(viewModel.userLocation.value)
                viewModel.searchWorkshops("old")
                runCurrent()
                assertEquals(true, viewModel.isLoading.value)

                viewModel.onSearchTextChanged("")
                runCurrent()
                observations.add(state())
                expectedStates.add(blankNearbyState)
                nearbyCallCounts.add(nearbyCalls)

                if (lateFailure) {
                    searchResponse.completeExceptionally(java.io.IOException("Old search failed"))
                } else {
                    searchResponse.complete(listOf(mockWorkshop("stale-search")))
                }
                runCurrent()
                observations.add(state())
                expectedStates.add(blankNearbyState)

                viewModel.onLocationUpdated(gpsLocation())
                runCurrent()
                observations.add(state())
                expectedStates.add(populatedNearbyState)
                nearbyCallCounts.add(nearbyCalls)

                // Clearing with an available location explicitly selects nearby too.
                viewModel.searchWorkshops("with-location")
                runCurrent()
                viewModel.onSearchTextChanged("")
                runCurrent()
                observations.add(state())
                expectedStates.add(populatedNearbyState)
                nearbyCallCounts.add(nearbyCalls)
            } finally {
                searchResponse.complete(emptyList())
                runCurrent()
            }
        }

        assertEquals(
            "Clear must invalidate both late success and failure, then allow nearby from GPS",
            expectedStates,
            observations
        )
        assertEquals(listOf(0, 1, 2, 0, 1, 2), nearbyCallCounts)
    }
}

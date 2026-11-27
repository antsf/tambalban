package com.tambal_ban.workshop.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.tambal_ban.TambalBanApp
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkshopListViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()
    private val workshopRepo = mockk<WorkshopRepository>()
    private val app = mockk<TambalBanApp>(relaxed = true)
    private lateinit var viewModel: WorkshopListViewModel

    private val sampleWorkshops = listOf(
        Workshop(id = "ws-1", name = "Tambal Ban Jaya", lat = -6.2, lon = 106.8, city = "Jakarta"),
        Workshop(id = "ws-2", name = "Tambal Ban Maju", lat = -6.21, lon = 106.81, city = "Jakarta")
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { app.workshopRepository } returns workshopRepo
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): WorkshopListViewModel {
        return WorkshopListViewModel(app)
    }

    @Test
    fun `fetchAllWorkshops success updates workshops LiveData`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchAllWorkshops empty result marks last page`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns emptyList()
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.workshops.value!!.isEmpty())
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchAllWorkshops exception sets error LiveData`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } throws RuntimeException("Network error")
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(viewModel.error.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchNearbyWorkshops success updates workshops LiveData`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.fetchNearbyWorkshops(-6.2, 106.8, 5000)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `fetchNearbyWorkshops exception sets error`() = runTest {
        coEvery { workshopRepo.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } throws RuntimeException("Timeout")
        viewModel = createViewModel()

        viewModel.fetchNearbyWorkshops(-6.2, 106.8, 5000)
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(viewModel.error.value)
    }

    @Test
    fun `searchWorkshops success updates workshops LiveData`() = runTest {
        coEvery { workshopRepo.searchWorkshops(any(), any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.searchWorkshops("Jaya")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `searchWorkshops ignores an old response completing after a newer query`() = runTest {
        val oldResults = listOf(sampleWorkshops[0].copy(name = "lama"))
        val newResults = listOf(sampleWorkshops[1].copy(name = "baru"))
        val oldStarted = CompletableDeferred<Unit>()
        val newStarted = CompletableDeferred<Unit>()
        val oldResponse = CompletableDeferred<List<Workshop>>()
        val newResponse = CompletableDeferred<List<Workshop>>()
        val newOffsets = mutableListOf<Int>()
        coEvery { workshopRepo.searchWorkshops("lama", any(), any(), any()) } coAnswers {
            oldStarted.complete(Unit)
            // A late repository response must be harmless even if cancellation is ignored.
            withContext(NonCancellable) { oldResponse.await() }
        }
        coEvery { workshopRepo.searchWorkshops("baru", any(), any(), any()) } coAnswers {
            newStarted.complete(Unit)
            val offset = arg<Int>(3)
            newOffsets.add(offset)
            if (offset == 0) newResponse.await() else emptyList()
        }
        viewModel = createViewModel()

        try {
            viewModel.searchWorkshops("lama")
            testDispatcher.scheduler.runCurrent()
            assertTrue("The old repository request must have started", oldStarted.isCompleted)

            viewModel.searchWorkshops("baru")
            testDispatcher.scheduler.runCurrent()
            assertTrue("The newer repository request must have started", newStarted.isCompleted)

            newResponse.complete(newResults)
            testDispatcher.scheduler.runCurrent()
            assertEquals(newResults, viewModel.workshops.value)

            oldResponse.complete(oldResults)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(
                "Only the newer query results must remain after the old response completes",
                newResults,
                viewModel.workshops.value
            )

            viewModel.loadMore()
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(listOf(0, 10), newOffsets)
            assertEquals(newResults, viewModel.workshops.value)
            assertNull(viewModel.error.value)
        } finally {
            newResponse.complete(newResults)
            oldResponse.complete(oldResults)
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    @Test
    fun `searchWorkshops preserves current loading and error after an old page fails`() = runTest {
        val newResults = listOf(sampleWorkshops[1].copy(name = "baru"))
        val oldPageStarted = CompletableDeferred<Unit>()
        val oldPageResponse = CompletableDeferred<List<Workshop>>()
        val newResponse = CompletableDeferred<List<Workshop>>()
        var newRequestCount = 0
        coEvery { workshopRepo.searchWorkshops("lama", any(), any(), 0) } returns sampleWorkshops
        coEvery { workshopRepo.searchWorkshops("lama", any(), any(), 10) } coAnswers {
            oldPageStarted.complete(Unit)
            withContext(NonCancellable) { oldPageResponse.await() }
        }
        coEvery { workshopRepo.searchWorkshops("baru", any(), any(), any()) } coAnswers {
            newRequestCount++
            newResponse.await()
        }
        viewModel = createViewModel()

        try {
            viewModel.searchWorkshops("lama")
            testDispatcher.scheduler.runCurrent()
            viewModel.loadMore()
            testDispatcher.scheduler.runCurrent()
            assertTrue(oldPageStarted.isCompleted)
            assertEquals(true, viewModel.isMoreLoading.value)

            // A changed query starts a new generation even when refresh is false.
            viewModel.searchWorkshops("baru", refresh = false)
            testDispatcher.scheduler.runCurrent()
            assertEquals(true, viewModel.isLoading.value)
            assertEquals(false, viewModel.isMoreLoading.value)
            assertEquals(emptyList<Workshop>(), viewModel.workshops.value)
            assertNull(viewModel.error.value)

            oldPageResponse.completeExceptionally(RuntimeException("Old page failed"))
            testDispatcher.scheduler.runCurrent()
            assertNull(viewModel.error.value)
            assertEquals(true, viewModel.isLoading.value)
            assertEquals(false, viewModel.isMoreLoading.value)
            assertEquals(emptyList<Workshop>(), viewModel.workshops.value)

            viewModel.loadMore()
            testDispatcher.scheduler.runCurrent()
            assertEquals("No pagination request may start while the first page is pending", 1, newRequestCount)

            newResponse.complete(newResults)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(newResults, viewModel.workshops.value)
            assertNull(viewModel.error.value)
            assertEquals(false, viewModel.isLoading.value)
            assertEquals(false, viewModel.isMoreLoading.value)
        } finally {
            oldPageResponse.complete(emptyList())
            newResponse.complete(newResults)
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    @Test
    fun `searchWorkshops with empty query calls fetchAllWorkshops`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.searchWorkshops("")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
    }

    @Test
    fun `fetchAllWorkshops refresh resets page and clears list`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops(refresh = true)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
    }

    @Test
    fun `fetchAllWorkshops sets isLoading true during fetch`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        assertTrue(viewModel.isLoading.value!!)

        testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(viewModel.isLoading.value!!)
    }
}

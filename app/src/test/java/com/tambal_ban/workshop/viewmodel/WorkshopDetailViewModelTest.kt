package com.tambal_ban.workshop.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.viewModelScope
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.workshop.data.Review
import com.tambal_ban.workshop.data.ReviewRepository
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopDetailLoad
import com.tambal_ban.workshop.data.WorkshopRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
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
class WorkshopDetailViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()
    private val workshopRepo = mockk<WorkshopRepository>()
    private val reviewRepo = mockk<ReviewRepository>()
    private val authRepo = mockk<AuthRepository>()
    private val app = mockk<TambalBanApp>()
    private lateinit var viewModel: WorkshopDetailViewModel

    private fun workshop(id: String, hours: String? = null, address: String? = null, phone: String? = null) = Workshop(
        id = id,
        name = "Bengkel $id",
        lat = -6.2,
        lon = 106.8,
        openingHours = hours,
        address = address,
        phone = phone
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { app.workshopRepository } returns workshopRepo
        every { app.reviewRepository } returns reviewRepo
        every { app.authRepository } returns authRepo
        every { authRepo.isLoggedIn() } returns false
        viewModel = WorkshopDetailViewModel(app)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadWorkshop reviews success emits review list`() = runTest {
        val reviews = listOf(
            Review(workshopId = "ws-1", rating = 5, comment = "Bagus"),
            Review(workshopId = "ws-1", rating = 4, comment = "Mantap")
        )
        coEvery { workshopRepo.getWorkshopById(any()) } returns workshop("ws-1")
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(reviews)

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(reviews, viewModel.reviews.value)
        assertFalse(viewModel.isLoading.value!!)
        assertEquals(WorkshopDetailLoad.Content::class, viewModel.loadState.value!!::class)
    }

    @Test
    fun `loadWorkshop reviews success with empty list emits empty`() = runTest {
        coEvery { workshopRepo.getWorkshopById(any()) } returns workshop("ws-1")
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.reviews.value!!.isEmpty())
    }

    @Test
    fun `reviews failure keeps the workshop content useful`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-1") } returns workshop("ws-1")
        coEvery { reviewRepo.getReviews(any()) } returns Result.failure(Exception("API error"))

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.Content)
        assertTrue(viewModel.reviews.value!!.isEmpty())
        assertTrue(viewModel.reviewsLoadFailed.value!!)
        assertTrue(viewModel.uiState.value != null)
    }

    @Test
    fun `sparse detail does not fabricate hours or placeholder values`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-1") } returns workshop("ws-1")
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        val ui = viewModel.uiState.value!!
        assertNull(ui.openingHours)
        assertNull(ui.fullAddress)
        assertNull(ui.phoneNumber)
        assertEquals("Bengkel ws-1", ui.name)
    }

    @Test
    fun `stored values are mapped without reinterpretation`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-1") } returns workshop(
            "ws-1",
            hours = "Sen-Sab 08:00-16:00",
            address = "Jl. Test 123",
            phone = "+62 812 3456 7890"
        )
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        val ui = viewModel.uiState.value!!
        assertEquals("Sen-Sab 08:00-16:00", ui.openingHours)
        assertEquals("Jl. Test 123", ui.fullAddress)
        assertEquals("+62 812 3456 7890", ui.phoneNumber)
    }

    @Test
    fun `missing or blank id becomes not found without touching the repository`() = runTest {
        viewModel.loadWorkshop(null)
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.NotFound)

        viewModel.loadWorkshop("   ")
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.NotFound)

        coVerify(exactly = 0) { workshopRepo.getWorkshopById(any()) }
        coVerify(exactly = 0) { reviewRepo.getReviews(any()) }
    }

    @Test
    fun `missing stored hours or address stay missing in state`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-1") } returns workshop("ws-1", hours = "  ", address = "  ")
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()

        val ui = viewModel.uiState.value!!
        assertNull(ui.openingHours)
        assertNull(ui.fullAddress)
    }

    @Test
    fun `null repository result becomes not found not an error`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-x") } returns null
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-x")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.NotFound)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `repository failure becomes retryable error that reloads the same id`() = runTest {
        coEvery { workshopRepo.getWorkshopById("ws-1") } throws java.io.IOException("Network error")
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(WorkshopDetailLoad.Error, viewModel.loadState.value)
        assertEquals("ws-1", viewModel.pendingWorkshopId)

        coEvery { workshopRepo.getWorkshopById("ws-1") } returns workshop("ws-1")
        viewModel.retryLoading()
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.Content)
        assertEquals("ws-1", viewModel.pendingWorkshopId)
    }

    @Test
    fun `loading a new id clears stale content before the response arrives`() = runTest {
        val first = CompletableDeferred<Workshop?>()
        val second = CompletableDeferred<Workshop?>()
        coEvery { workshopRepo.getWorkshopById("ws-a") } coAnswers { first.await() }
        coEvery { workshopRepo.getWorkshopById("ws-b") } coAnswers { second.await() }
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-a")
        testDispatcher.scheduler.runCurrent()
        first.complete(workshop("ws-a"))
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.Content)

        viewModel.loadWorkshop("ws-b")
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.Loading)
        assertNull(viewModel.uiState.value)
        assertNull(viewModel.workshop.value)

        viewModel.loadWorkshop(" ")
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.loadState.value is WorkshopDetailLoad.NotFound)
        assertNull(viewModel.uiState.value)
    }

    @Test
    fun `previous target completion and failure cannot override the current one`() = runTest {
        val oldResponse = CompletableDeferred<Workshop?>()
        val newResponse = CompletableDeferred<Workshop?>()
        coEvery { workshopRepo.getWorkshopById("ws-old") } coAnswers { withContext(NonCancellable) { oldResponse.await() } }
        coEvery { workshopRepo.getWorkshopById("ws-new") } coAnswers { newResponse.await() }
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        try {
            viewModel.loadWorkshop("ws-old")
            testDispatcher.scheduler.runCurrent()
            viewModel.loadWorkshop("ws-new")
            testDispatcher.scheduler.runCurrent()

            newResponse.complete(workshop("ws-new"))
            testDispatcher.scheduler.runCurrent()
            assertTrue(viewModel.loadState.value is WorkshopDetailLoad.Content)
            assertEquals("ws-new", viewModel.uiState.value!!.id)
            val afterContent = viewModel.loadState.value

            oldResponse.complete(workshop("ws-old"))
            testDispatcher.scheduler.runCurrent()
            assertEquals(afterContent, viewModel.loadState.value)
            assertEquals("ws-new", viewModel.uiState.value!!.id)

            oldResponse.completeExceptionally(java.io.IOException("stale failure"))
            testDispatcher.scheduler.runCurrent()
            assertEquals(afterContent, viewModel.loadState.value)
        } finally {
            oldResponse.complete(workshop("ws-old"))
            newResponse.complete(workshop("ws-new"))
            testDispatcher.scheduler.runCurrent()
        }
    }

    @Test
    fun `scope cancellation is not surfaced as a user-facing error`() = runTest {
        val response = CompletableDeferred<Workshop?>()
        coEvery { workshopRepo.getWorkshopById("ws-1") } coAnswers { response.await() }
        coEvery { reviewRepo.getReviews(any()) } returns Result.success(emptyList())

        viewModel.loadWorkshop("ws-1")
        testDispatcher.scheduler.runCurrent()
        assertEquals(WorkshopDetailLoad.Loading, viewModel.loadState.value)

        viewModel.viewModelScope.cancel()
        response.complete(workshop("ws-1"))
        testDispatcher.scheduler.runCurrent()

        assertEquals(WorkshopDetailLoad.Loading, viewModel.loadState.value)
    }
}

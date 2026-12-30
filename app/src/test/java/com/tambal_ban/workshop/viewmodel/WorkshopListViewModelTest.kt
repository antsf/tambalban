package com.tambal_ban.workshop.viewmodel

import android.location.Location
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.MutableLiveData
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.location.LocationService
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    private val location = MutableLiveData<Location?>(null)
    private val locationService = mockk<LocationService>()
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
        mockkObject(LocationService)
        every { LocationService.getInstance(app) } returns locationService
        every { locationService.location } returns location
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(LocationService)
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
    fun `fetchAllWorkshops empty result gives an empty list`() = runTest {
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
    fun `searchWorkshops success updates workshops LiveData`() = runTest {
        coEvery { workshopRepo.searchWorkshops(any(), any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.searchWorkshops("Jaya")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops, viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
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
    fun `fetchAllWorkshops sets isLoading true during fetch`() = runTest {
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } coAnswers { delay(10); sampleWorkshops }
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.isLoading.value!!)

        testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `workshops are sorted from the nearest when the location is known`() = runTest {
        location.value = mockk { every { latitude } returns -6.21; every { longitude } returns 106.81 }
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns sampleWorkshops
        viewModel = createViewModel()

        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("ws-2", "ws-1"), viewModel.workshops.value!!.map { it.id })
        assertEquals(0.0, viewModel.workshops.value!!.first().distance!!, 0.001)
    }

    @Test
    fun `filters keep only workshops with that data`() = runTest {
        val phone = sampleWorkshops[0].copy(phone = "0812")
        val hours = sampleWorkshops[1].copy(openingHours = "24 jam", phone = " ")
        coEvery { workshopRepo.getAllWorkshops(any(), any(), any()) } returns listOf(phone, hours)
        viewModel = createViewModel()
        viewModel.fetchAllWorkshops()
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.onlyWithPhone = true
        assertEquals(listOf(phone), viewModel.workshops.value)
        viewModel.onlyWithHours = true
        assertTrue(viewModel.workshops.value!!.isEmpty())
        viewModel.onlyWithPhone = false
        assertEquals(listOf(hours), viewModel.workshops.value)
    }

    @Test
    fun `a slow older search does not replace the newer one`() = runTest {
        coEvery { workshopRepo.searchWorkshops("lama", any(), any(), any()) } coAnswers { delay(5000); sampleWorkshops }
        coEvery { workshopRepo.searchWorkshops("baru", any(), any(), any()) } returns sampleWorkshops.take(1)
        viewModel = createViewModel()

        viewModel.searchWorkshops("lama")
        testDispatcher.scheduler.advanceTimeBy(100)
        viewModel.searchWorkshops("baru")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(sampleWorkshops.take(1), viewModel.workshops.value)
        assertFalse(viewModel.isLoading.value!!)
    }
}

package com.tambal_ban.workshop.viewmodel

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.SavedStateHandle
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.location.Area
import com.tambal_ban.core.location.areaAt
import com.tambal_ban.core.network.ServerError
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.WorkshopRepository
import com.tambal_ban.workshop.data.WorkshopSubmission
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddWorkshopViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<WorkshopRepository>()
    private val app = mockk<TambalBanApp>(relaxed = true)
    private lateinit var viewModel: AddWorkshopViewModel

    private val here = doubleArrayOf(-6.2561, 106.7901)
    private val near = Workshop(id = "near", name = "JK Wheel", lat = -6.2562, lon = 106.7901)
    private val nearer = Workshop(id = "nearer", name = "Revo Wheels", lat = -6.2561, lon = 106.7901)
    private val far = Workshop(id = "far", name = "Jauh", lat = -6.2575, lon = 106.7901)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic("com.tambal_ban.core.location.AreaKt")
        coEvery { areaAt(any(), any(), any()) } returns Area("Jalan Radio Dalam", "Jakarta Selatan", "DKI Jakarta")
        every { app.workshopRepository } returns repository
        listed()
        viewModel = AddWorkshopViewModel(app, SavedStateHandle())
    }

    @After
    fun tearDown() {
        unmockkStatic("com.tambal_ban.core.location.AreaKt")
        Dispatchers.resetMain()
    }

    private fun listed(vararg workshops: Workshop) {
        coEvery { repository.getNearbyWorkshops(any(), any(), any(), any(), any(), any()) } returns workshops.toList()
    }

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    @Test
    fun `without a pin there is no next step`() {
        viewModel.next()
        settle()
        assertFalse(viewModel.onForm.value!!)
    }

    @Test
    fun `each workshop within 100 m is asked about once, nearest first`() {
        listed(far, near, nearer)
        viewModel.movePin(here)
        settle()
        assertEquals("nearer", viewModel.twin.value?.id)

        viewModel.next()
        settle()
        assertEquals("near", viewModel.twin.value?.id)
        assertFalse(viewModel.onForm.value!!)

        viewModel.next()
        settle()
        assertNull(viewModel.twin.value)
        assertTrue(viewModel.onForm.value!!)
    }

    @Test
    fun `next asks before the check for the pin has finished`() {
        listed(near)
        viewModel.movePin(here)
        viewModel.next()
        settle()
        assertEquals("near", viewModel.twin.value?.id)
        assertFalse(viewModel.onForm.value!!)
    }

    @Test
    fun `only the rough place is looked up`() {
        viewModel.movePin(here)
        viewModel.next()
        settle()
        coVerify { repository.getNearbyWorkshops(-6.256, 106.79, 200, any(), any(), any()) }
        coVerify { areaAt(any(), -6.256, 106.79) }
    }

    @Test
    fun `the area of the pin is sent along`() {
        coEvery { repository.addWorkshop(any(), any(), any()) } returns Result.success(near)
        viewModel.movePin(here)
        viewModel.next()
        settle()

        viewModel.submit(WorkshopSubmission("JK Wheel", here[0], here[1]))
        settle()

        coVerify { repository.addWorkshop(match { it.city == "Jakarta Selatan" && it.province == "DKI Jakarta" }, null, any()) }
        assertTrue(viewModel.result.value!!.isSuccess)
    }

    @Test
    fun `a refused submission is a failure and keeps the form open`() {
        coEvery { repository.addWorkshop(any(), any(), any()) } returns Result.failure(ServerError("Terlalu banyak kiriman."))
        viewModel.movePin(here)
        viewModel.next()
        settle()

        viewModel.submit(WorkshopSubmission("JK Wheel", here[0], here[1]))
        settle()

        assertEquals("Terlalu banyak kiriman.", viewModel.result.value!!.exceptionOrNull()!!.message)
        assertTrue(viewModel.onForm.value!!)
        assertFalse(viewModel.isLoading.value!!)
    }
}

package com.tambal_ban.auth.viewmodel

import androidx.lifecycle.viewModelScope
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.auth.data.Profile
import com.tambal_ban.auth.data.ProfileRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
class ProfileViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()
    private val profileRepo = mockk<ProfileRepository>()
    private val authRepo = mockk<AuthRepository>()
    private val app = mockk<TambalBanApp>()
    private lateinit var viewModel: ProfileViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any(), any()) } returns 0
        every { app.profileRepository } returns profileRepo
        every { app.authRepository } returns authRepo
        every { authRepo.isLoggedIn() } returns true
        viewModel = ProfileViewModel(app)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkStatic(android.util.Log::class)
    }

    @Test
    fun `getProfile success updates profile`() = runTest {
        val profile = Profile(id = "u1", fullName = "Test User", email = "test@example.com", phone = "08123456789")
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.getProfile(any()) } returns Result.success(profile)

        viewModel.getProfile()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(profile, viewModel.profile.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `getProfile failure sets error`() = runTest {
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.getProfile(any()) } returns Result.failure(Exception("Profile not found"))

        viewModel.getProfile()
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.profile.value)
        assertNotNull(viewModel.error.value)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `getProfile when userId null does nothing`() {
        every { authRepo.getUserId() } returns null

        viewModel.getProfile()

        assertNull(viewModel.profile.value)
    }

    @Test
    fun `updateProfile success sets isUpdateSuccess`() = runTest {
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.updateProfile(any(), any()) } returns Result.success(Unit)
        coEvery { profileRepo.getProfile(any()) } returns Result.success(Profile(id = "u1"))

        viewModel.updateProfile("New Name", "08123456789")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.isUpdateSuccess.value!!)
        assertFalse(viewModel.isLoading.value!!)
    }

    @Test
    fun `logout clears session`() {
        every { authRepo.logout() } just runs

        viewModel.logout()

        verify { authRepo.logout() }
        assertTrue(viewModel.isLoggedOut.value!!)
    }

    @Test
    fun `avatar completion preserves text draft without closing or rebinding form`() = runTest {
        val avatarUrl = "https://invalid.example/avatar.png"
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.uploadAvatar(any(), any(), any()) } returns Result.success(avatarUrl)
        coEvery {
            profileRepo.updateProfile("u1", mapOf("avatar_url" to avatarUrl))
        } returns Result.success(Unit)
        coEvery { profileRepo.getProfile(any()) } returns Result.success(Profile(id = "u1"))

        viewModel.uploadAvatar(byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte()), "image/png")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) {
            profileRepo.updateProfile("u1", mapOf("avatar_url" to avatarUrl))
        }
        assertEquals(false, viewModel.isUploading.value)
        assertEquals(avatarUrl, viewModel.avatarUrl.value)
        assertFalse("Avatar completion must not close the text-editing form", viewModel.isUpdateSuccess.value == true)
        coVerify(exactly = 0) { profileRepo.getProfile(any()) }
    }

    @Test
    fun `avatar patch retains upload owner when current account changes`() = runTest {
        val avatarUrl = "https://invalid.example/avatar.png"
        every { authRepo.getUserId() } returns "u1"
        coEvery { profileRepo.uploadAvatar("u1", any(), any()) } answers {
            every { authRepo.getUserId() } returns "u2"
            Result.success(avatarUrl)
        }
        coEvery {
            profileRepo.updateProfile("u1", mapOf("avatar_url" to avatarUrl))
        } returns Result.success(Unit)

        viewModel.uploadAvatar(byteArrayOf(1), "image/png")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(avatarUrl, viewModel.avatarUrl.value)
        assertEquals(false, viewModel.isUploading.value)
        coVerify(exactly = 0) { profileRepo.updateProfile("u2", any()) }
        coVerify(exactly = 0) { profileRepo.getProfile(any()) }
    }

    @Test
    fun `avatar upload and patch failures settle loading without publishing success`() = runTest {
        val avatarUrl = "https://invalid.example/avatar.png"
        every { authRepo.getUserId() } returns "u1"
        for (failAtPatch in listOf(false, true)) {
            viewModel = ProfileViewModel(app)
            val message = if (failAtPatch) "Patch failed" else "Upload failed"
            coEvery { profileRepo.uploadAvatar(any(), any(), any()) } returns if (failAtPatch) {
                Result.success(avatarUrl)
            } else {
                Result.failure(IllegalStateException(message))
            }
            coEvery { profileRepo.updateProfile(any(), any()) } returns Result.failure(IllegalStateException(message))

            viewModel.uploadAvatar(byteArrayOf(1), "image/png")
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(message, viewModel.error.value)
            assertEquals(false, viewModel.isUploading.value)
            assertNull(viewModel.avatarUrl.value)
            assertFalse(viewModel.isUpdateSuccess.value == true)
        }
        coVerify(exactly = 0) { profileRepo.getProfile(any()) }
    }

    @Test
    fun `avatar cancellation stays cancellation and settles upload state`() = runTest {
        val avatarUrl = "https://invalid.example/avatar.png"
        every { authRepo.getUserId() } returns "u1"
        for (cancelAtPatch in listOf(false, true)) {
            viewModel = ProfileViewModel(app)
            coEvery { profileRepo.uploadAvatar(any(), any(), any()) } returns if (cancelAtPatch) {
                Result.success(avatarUrl)
            } else {
                Result.failure(CancellationException("Upload cancelled"))
            }
            coEvery { profileRepo.updateProfile(any(), any()) } throws CancellationException("Patch cancelled")

            viewModel.uploadAvatar(byteArrayOf(1), "image/png")
            val uploadJob = viewModel.viewModelScope.coroutineContext[Job]?.children?.singleOrNull()
            assertNotNull(uploadJob)
            var completionCause: Throwable? = null
            uploadJob?.invokeOnCompletion { completionCause = it }
            testDispatcher.scheduler.advanceUntilIdle()

            assertTrue(completionCause is CancellationException)
            assertEquals(false, viewModel.isUploading.value)
            assertNull(viewModel.error.value)
            assertNull(viewModel.avatarUrl.value)
            assertFalse(viewModel.isUpdateSuccess.value == true)
        }
        coVerify(exactly = 0) { profileRepo.getProfile(any()) }
    }
}

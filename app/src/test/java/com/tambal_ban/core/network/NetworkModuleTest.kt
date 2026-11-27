package com.tambal_ban.core.network

import com.tambal_ban.core.utils.AuthPrefs
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.slot
import io.mockk.unmockkConstructor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit

class NetworkModuleTest {

    @After
    fun tearDown() {
        unmockkConstructor(Retrofit.Builder::class)
    }

    @Test
    fun `active client never logs authentication headers or bodies`() {
        val client = slot<OkHttpClient>()
        val retrofit = mockk<Retrofit>()
        val service = mockk<SupabaseService>()
        mockkConstructor(Retrofit.Builder::class)
        // Ignore the configured URL: construction must not create a real service or request.
        every { anyConstructed<Retrofit.Builder>().baseUrl(any<String>()) } answers {
            self as Retrofit.Builder
        }
        every { anyConstructed<Retrofit.Builder>().client(capture(client)) } answers {
            self as Retrofit.Builder
        }
        every { anyConstructed<Retrofit.Builder>().addConverterFactory(any()) } answers {
            self as Retrofit.Builder
        }
        every { anyConstructed<Retrofit.Builder>().build() } returns retrofit
        every { retrofit.create(SupabaseService::class.java) } returns service

        NetworkModule.provideSupabaseService(mockk<AuthPrefs>())

        client.captured.interceptors.filterIsInstance<HttpLoggingInterceptor>().forEach {
            assertEquals(
                "The active auth client must not log credentials, headers or response bodies",
                HttpLoggingInterceptor.Level.NONE,
                it.level
            )
        }
    }
}

package com.tambal_ban.core.network

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.tambal_ban.auth.data.AuthRepository
import com.tambal_ban.auth.data.AuthResponse
import com.tambal_ban.auth.data.User
import com.tambal_ban.core.utils.AuthPrefs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkConstructor
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthSessionTest {

    private lateinit var memory: MemoryPreferences
    private lateinit var prefs: AuthPrefs

    @Before
    fun setUp() {
        memory = MemoryPreferences()
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        val masterKey = mockk<MasterKey>()
        mockkConstructor(MasterKey.Builder::class)
        every { anyConstructed<MasterKey.Builder>().setKeyScheme(any()) } answers {
            self as MasterKey.Builder
        }
        every { anyConstructed<MasterKey.Builder>().build() } returns masterKey
        mockkStatic(EncryptedSharedPreferences::class)
        every {
            EncryptedSharedPreferences.create(
                any<Context>(),
                any<String>(),
                any<MasterKey>(),
                any<EncryptedSharedPreferences.PrefKeyEncryptionScheme>(),
                any<EncryptedSharedPreferences.PrefValueEncryptionScheme>()
            )
        } returns memory.preferences
        prefs = AuthPrefs(context)
    }

    @After
    fun tearDown() {
        unmockkStatic(EncryptedSharedPreferences::class)
        unmockkConstructor(MasterKey.Builder::class)
    }

    @Test
    fun `clear removes session but preserves theme and update cooldown`() {
        saveSession("a")
        saveSettings()

        prefs.clear()

        assertEquals(emptyMap<String, String?>(), session().filterValues { it != null })
        assertFalse(prefs.isLoggedIn())
        assertSettings()
    }

    @Test
    fun `late rejected token A cannot clear session B`() {
        saveSession("a")

        reject("rest/v1/users_profile") { sent ->
            assertEquals("Bearer token-a", sent.header("Authorization"))
            saveSession("b")
        }

        assertEquals(expectedSession("b"), session())
        assertTrue(prefs.isLoggedIn())
    }

    @Test
    fun `late anonymous rejection cannot clear a newly logged in session`() {
        reject("rest/v1/tambal_ban") { sent ->
            assertEquals("Bearer synthetic-anon", sent.header("Authorization"))
            saveSession("b")
        }

        assertEquals(expectedSession("b"), session())
        assertTrue(prefs.isLoggedIn())
    }

    @Test
    fun `only current non-auth rejection invalidates session and preserves settings`() {
        saveSession("a")
        saveSettings()

        reject("auth/v1/token?grant_type=password")

        assertEquals(expectedSession("a"), session())
        assertSettings()

        reject("rest/v1/users_profile")

        assertEquals(emptyMap<String, String?>(), session().filterValues { it != null })
        assertFalse(prefs.isLoggedIn())
        assertSettings()
    }

    @Test
    fun `login publishes tokens and identity in one preference application`() = runTest {
        val service = mockk<SupabaseService>()
        val response = AuthResponse("token-b", "refresh-b", User("user-b", "b@invalid.example"))
        coEvery { service.login(any()) } returns retrofit2.Response.success(response)

        val result = AuthRepository(service, prefs).login("b@invalid.example", "synthetic-password")

        assertTrue(result.isSuccess)
        assertEquals(expectedSession("b"), session())
        assertEquals(
            "Readers must never see a partially published authentication session",
            listOf(expectedSession("b")),
            memory.applications
        )
    }

    @Test
    fun `login without server email removes previous account email atomically`() = runTest {
        saveSession("a")
        memory.applications.clear()
        val service = mockk<SupabaseService>()
        val response = AuthResponse("token-b", "refresh-b", User("user-b"))
        coEvery { service.login(any()) } returns retrofit2.Response.success(response)

        val result = AuthRepository(service, prefs).login("b@invalid.example", "synthetic-password")

        val expected = expectedSession("b") + ("user_email" to null)
        assertTrue(result.isSuccess)
        assertEquals(expected, session())
        assertNull(prefs.getEmail())
        assertEquals(listOf(expected), memory.applications)
    }

    private fun saveSession(account: String) {
        prefs.saveAccessToken("token-$account")
        prefs.saveRefreshToken("refresh-$account")
        prefs.saveUserId("user-$account")
        prefs.saveEmail("$account@invalid.example")
    }

    private fun expectedSession(account: String): Map<String, String?> = mapOf(
        "access_token" to "token-$account",
        "refresh_token" to "refresh-$account",
        "user_id" to "user-$account",
        "user_email" to "$account@invalid.example"
    )

    private fun session(): Map<String, String?> = mapOf(
        "access_token" to prefs.getAccessToken(),
        "refresh_token" to prefs.getRefreshToken(),
        "user_id" to prefs.getUserId(),
        "user_email" to prefs.getEmail()
    )

    private fun saveSettings() {
        prefs.setNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        prefs.setLastUpdatePromptTime(123456789L)
    }

    private fun assertSettings() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, prefs.getNightMode())
        assertEquals(123456789L, prefs.getLastUpdatePromptTime())
    }

    private fun reject(path: String, onProceed: (Request) -> Unit = {}) {
        val url = "https://invalid.example/$path".toHttpUrl()
        val request = mockk<Request>()
        val builder = mockk<Request.Builder>()
        val chain = mockk<Interceptor.Chain>()
        var authorization: String? = null
        every { request.url } returns url
        every { request.newBuilder() } returns builder
        // Stub API-reference headers without exposing configured constants in requests or output.
        every { builder.addHeader(any(), any()) } returns builder
        every { builder.header(any(), any()) } answers {
            if (firstArg<String>() == "Authorization") {
                authorization = if (prefs.getAccessToken().isNullOrEmpty()) {
                    "Bearer synthetic-anon"
                } else {
                    secondArg<String>()
                }
            }
            builder
        }
        every { builder.build() } answers {
            Request.Builder().url(url).apply {
                authorization?.let { header("Authorization", it) }
            }.build()
        }
        every { chain.request() } returns request
        every { chain.proceed(any()) } answers {
            val sent = firstArg<Request>()
            onProceed(sent)
            Response.Builder()
                .request(sent)
                .protocol(Protocol.HTTP_1_1)
                .code(401)
                .message("Unauthorized")
                .body("".toResponseBody())
                .build()
        }

        AuthInterceptor(prefs).intercept(chain).close()
    }

    // SharedPreferences interface seam; encrypted storage representation is not simulated.
    private class MemoryPreferences {
        val preferences = mockk<SharedPreferences>()
        val applications = mutableListOf<Map<String, Any?>>()
        private val values = mutableMapOf<String, Any>()

        init {
            every { preferences.getString(any(), any()) } answers {
                values[firstArg<String>()] as? String ?: secondArg<String?>()
            }
            every { preferences.getInt(any(), any()) } answers {
                values[firstArg<String>()] as? Int ?: secondArg<Int>()
            }
            every { preferences.getLong(any(), any()) } answers {
                values[firstArg<String>()] as? Long ?: secondArg<Long>()
            }
            every { preferences.contains(any()) } answers { values.containsKey(firstArg<String>()) }
            every { preferences.getAll() } answers { values.toMap() }
            every { preferences.edit() } answers { editor() }
        }

        private fun editor(): SharedPreferences.Editor {
            val editor = mockk<SharedPreferences.Editor>()
            val pending = mutableMapOf<String, Any?>()
            var clear = false
            every { editor.putString(any(), any()) } answers {
                pending[firstArg<String>()] = secondArg<String?>()
                editor
            }
            every { editor.putInt(any(), any()) } answers {
                pending[firstArg<String>()] = secondArg<Int>()
                editor
            }
            every { editor.putLong(any(), any()) } answers {
                pending[firstArg<String>()] = secondArg<Long>()
                editor
            }
            every { editor.remove(any()) } answers {
                pending[firstArg<String>()] = null
                editor
            }
            every { editor.clear() } answers {
                clear = true
                editor
            }
            fun publish() {
                if (clear) values.clear()
                pending.forEach { (key, value) ->
                    if (value == null) values.remove(key) else values[key] = value
                }
                applications.add(pending.toMap())
            }
            every { editor.apply() } answers { publish() }
            every { editor.commit() } answers {
                publish()
                true
            }
            return editor
        }
    }
}

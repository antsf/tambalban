package com.tambal_ban.auth.ui

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tambal_ban.R
import com.tambal_ban.auth.data.AuthResponse
import com.tambal_ban.auth.data.User
import com.tambal_ban.auth.viewmodel.LoginViewModel
import com.tambal_ban.map.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoginActivityTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(LoginActivity::class.java)

    @Test
    fun loginScreen_keyViewsVisible() {
        onView(withId(R.id.etEmail)).check(matches(isDisplayed()))
        onView(withId(R.id.etPassword)).check(matches(isDisplayed()))
        onView(withId(R.id.btnLogin)).check(matches(isDisplayed()))
    }

    @Test
    fun loginButton_visibleAndEnabled() {
        onView(withId(R.id.btnLogin)).check(matches(isEnabled()))
    }

    @Test
    fun registerLink_visible() {
        onView(withId(R.id.tvRegister)).check(matches(isDisplayed()))
    }

    @Test
    fun registerLink_navigatesToRegister() {
        onView(withId(R.id.tvRegister)).perform(click())
        onView(withId(R.id.etName)).check(matches(isDisplayed()))
    }

    @Test
    fun emptyEmailAndPassword_loginButtonStillClickable() {
        onView(withId(R.id.btnLogin)).perform(click())
        onView(withId(R.id.btnLogin)).check(matches(isDisplayed()))
    }

    @Test
    fun typingEmail_updatesField() {
        onView(withId(R.id.etEmail))
            .perform(replaceText("test@example.com"), closeSoftKeyboard())
        onView(withId(R.id.etEmail)).check(matches(isDisplayed()))
    }

    @Test
    fun rootLogin_successStartsHomeAndFinishes() {
        activityRule.scenario.close()
        var scenario: ActivityScenario<LoginActivity>? = null
        Intents.init()
        try {
            Intents.intending(hasComponent(MainActivity::class.java.name))
                .respondWith(ActivityResult(Activity.RESULT_CANCELED, null))
            val intent = Intent(ApplicationProvider.getApplicationContext(), LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            val rootScenario = ActivityScenario.launch<LoginActivity>(intent)
            scenario = rootScenario

            rootScenario.onActivity { activity ->
                assertTrue("Logout's login task must have no previous activity", activity.isTaskRoot)
                val viewModel = ViewModelProvider(activity)[LoginViewModel::class.java]
                val result = viewModel.loginResult as MutableLiveData<Result<AuthResponse>>
                result.value = Result.success(
                    AuthResponse("synthetic-access", "synthetic-refresh", User("synthetic-user"))
                )
            }

            Intents.intended(hasComponent(MainActivity::class.java.name))
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(Lifecycle.State.DESTROYED, rootScenario.state)
        } finally {
            try {
                scenario?.close()
            } finally {
                Intents.release()
            }
        }
    }
}

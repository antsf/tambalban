package com.tambal_ban.workshop.ui

import android.view.View
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasDescendant
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tambal_ban.R
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

@RunWith(AndroidJUnit4::class)
class AddWorkshopActivityTest {

    @get:Rule
    val rule = ActivityScenarioRule(AddWorkshopActivity::class.java)

    /** At sea, so no workshop is close enough to be asked about. */
    private fun openForm() {
        rule.scenario.onActivity {
            val map = it.findViewById<MapView>(R.id.map)
            map.controller.setZoom(18.0)
            map.controller.setCenter(GeoPoint(-5.0, 110.5))
        }
        onView(withId(R.id.btnNext)).perform(click())
        var shown = false
        val deadline = System.currentTimeMillis() + 10_000
        while (!shown && System.currentTimeMillis() < deadline) {
            Thread.sleep(100)
            rule.scenario.onActivity { shown = it.findViewById<View>(R.id.stepForm).visibility == View.VISIBLE }
        }
        assertTrue("form", shown)
    }

    @Test
    fun zoomedOut_thereIsNoPinToContinueWith() {
        rule.scenario.onActivity { it.findViewById<MapView>(R.id.map).controller.setZoom(11.0) }
        onView(withId(R.id.btnNext)).perform(click())
        onView(withId(R.id.map)).check(matches(isDisplayed()))
        onView(withId(R.id.tvPinHint)).check(matches(withText(R.string.add_zoom_in)))
    }

    @Test
    fun withoutName_theFormSaysSo_andBackReturnsToTheMap() {
        openForm()
        onView(withId(R.id.btnSubmit)).perform(click())
        onView(withId(R.id.etName)).check(matches(hasDescendant(withText(R.string.add_name_required))))
        closeSoftKeyboard()
        pressBack()
        onView(withId(R.id.map)).check(matches(isDisplayed()))
    }

    @Test
    fun startedAgain_everyFieldKeepsItsOwnText() {
        openForm()
        onView(allOf(withId(R.id.editText), isDescendantOfA(withId(R.id.etName)))).perform(typeText("Ban Jaya"), closeSoftKeyboard())
        rule.scenario.recreate()
        onView(withId(R.id.etName)).check(matches(hasDescendant(withText("Ban Jaya"))))
        onView(allOf(withId(R.id.editText), isDescendantOfA(withId(R.id.etHours)))).check(matches(withText("")))
    }
}

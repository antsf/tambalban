package com.tambal_ban.workshop.ui

import android.content.Intent
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.core.utils.Constants
import com.tambal_ban.workshop.data.Workshop
import com.tambal_ban.workshop.data.database.mappers.WorkshopMapper
import com.tambal_ban.workshop.data.database.WorkshopDbHelper
import org.hamcrest.Matchers.not
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkshopDetailActivityTest {

    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as TambalBanApp

    /** The server does not know this id, so the screen falls back to the copy on the phone. */
    private fun open(phone: String?, check: () -> Unit) {
        val id = "tes-detail"
        val workshop = Workshop(id = id, name = "Bengkel Tes", lat = -6.2, lon = 106.8, phone = phone)
        app.dbHelper.writableDatabase.insert(WorkshopDbHelper.TABLE_WORKSHOPS, null, WorkshopMapper.toContentValues(workshop))
        try {
            val intent = Intent(app, WorkshopDetailActivity::class.java).putExtra(Constants.EXTRA_WORKSHOP_ID, id)
            ActivityScenario.launch<WorkshopDetailActivity>(intent).use { scenario ->
                val deadline = System.currentTimeMillis() + 10_000
                var ready = false
                while (!ready && System.currentTimeMillis() < deadline) {
                    scenario.onActivity { ready = it.findViewById<View>(R.id.content).visibility == View.VISIBLE }
                    Thread.sleep(100)
                }
                check()
            }
        } finally {
            app.dbHelper.writableDatabase.delete(WorkshopDbHelper.TABLE_WORKSHOPS, "${WorkshopDbHelper.COLUMN_ID} = ?", arrayOf(id))
        }
    }

    @Test
    fun withPhone_offersCallAndRoute() = open("0812") {
        onView(withId(R.id.tvWorkshopName)).check(matches(withText("Bengkel Tes")))
        onView(withId(R.id.btnCall)).check(matches(isDisplayed()))
        onView(withId(R.id.btnRoute)).check(matches(isDisplayed()))
    }

    @Test
    fun withoutPhone_offersOnlyRouteAndNamesTheGap() = open(null) {
        onView(withId(R.id.btnCall)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btnNavigate)).check(matches(isDisplayed()))
        onView(withId(R.id.tvMissing)).check(matches(withText("Belum ada data: alamat, telepon, dan jam buka.")))
    }
}

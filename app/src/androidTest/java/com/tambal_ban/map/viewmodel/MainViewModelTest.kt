package com.tambal_ban.map.viewmodel

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainViewModelTest {

    // null is how the map screen knows it is still waiting for a location
    @Test
    fun settingUnchangedFilters_publishesNoList() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val viewModel = MainViewModel(ApplicationProvider.getApplicationContext<Application>())
            viewModel.onlyWithPhone = false
            viewModel.onlyWithHours = false
            assertNull(viewModel.workshops.value)
        }
    }
}

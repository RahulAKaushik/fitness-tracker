package com.steadygym

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.steadygym.data.RestTimer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlanScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private fun app() = ApplicationProvider.getApplicationContext<GymApplication>()

    @Test fun versionLabelIsReadFromTheBuildVersion() {
        RestTimer(app()).cancel(); app().repository.close(); app().deleteDatabase("steady-gym.db")
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(15000) { compose.onAllNodesWithText("Mon").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Plan").performClick()
            compose.onNodeWithTag("planList").performScrollToNode(hasText("Steady Gym · ${BuildConfig.VERSION_NAME}", substring = true))
            compose.onNodeWithText("Steady Gym · ${BuildConfig.VERSION_NAME}", substring = true).assertExists()
        }
    }
}

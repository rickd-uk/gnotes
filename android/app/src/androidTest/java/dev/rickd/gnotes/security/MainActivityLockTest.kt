package dev.rickd.gnotes.security

import android.view.WindowManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.rickd.gnotes.MainActivity
import org.junit.*
import org.junit.Assert.*

class MainActivityLockTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun realActivityStartsLockedAndRecreationCannotRestoreAnUnlockGrant() {
        compose.runOnUiThread { compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        compose.runOnIdle { assertTrue(compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        compose.onNodeWithText("Unlock GNotes").assertExists()
    }
}

package dev.rickd.gnotes.security

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.rickd.gnotes.ui.AppLockGate
import org.junit.*
import org.junit.Assert.*

/** Synthetic callbacks only; never injects an unlock grant into MainActivity. */
class AppLockScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val lock = AppLock()
    private var token: Long? = null
    private var opened = 0
    private fun show() {
        compose.runOnUiThread {
            compose.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); lock.resume(false)
        }
        compose.setContent {
            AppLockGate(lock, { token = lock.begin(true) }, {}) {
                LaunchedEffect(Unit) { opened++ }
                var route by rememberSaveable { mutableStateOf(false) }
                Column {
                    Text(if (route) "Synthetic account route" else "Synthetic local route")
                    Button(onClick = { route = true }) { Text("Open synthetic account") }
                }
            }
        }
    }
    private fun unlock() {
        compose.onNodeWithText("Unlock GNotes").performClick()
        compose.runOnIdle { lock.succeeded(token!!, false) }
    }
    @Test fun lockedContentIsNotComposedOrAccessibleUntilAuthenticated() {
        show(); compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        compose.onNodeWithText("Synthetic local route").assertDoesNotExist(); assertEquals(0, opened)
        unlock(); compose.onNodeWithText("Synthetic local route").assertIsDisplayed()
        assertEquals(1, opened)
    }
    @Test fun lockingRemovesSemanticsAndUnlockRestoresNavigationWithoutSavingADeviceGrant() {
        show(); unlock(); compose.onNodeWithText("Open synthetic account").performClick()
        compose.runOnIdle { lock.pause(); lock.stop(); lock.resume(false) }
        compose.onNodeWithText("Synthetic account route").assertDoesNotExist()
        compose.onNodeWithText("GNotes locked").assertIsDisplayed()
        unlock(); compose.onNodeWithText("Synthetic account route").assertIsDisplayed()
    }
    @Test fun canceledAuthenticationLeavesNoContentAndCanBeRetried() {
        show(); compose.onNodeWithText("Unlock GNotes").performClick()
        compose.runOnIdle { lock.failed(token!!) }
        compose.onNodeWithText("Synthetic local route").assertDoesNotExist()
        compose.onNodeWithText("Unlock GNotes").assertIsEnabled(); assertEquals(0, opened)
    }
}

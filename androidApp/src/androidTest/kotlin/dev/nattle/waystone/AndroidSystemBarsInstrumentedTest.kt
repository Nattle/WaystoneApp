package dev.nattle.waystone

import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidSystemBarsInstrumentedTest {
    @Test
    fun systemBarIconsFollowThemeAndConnectedTrackerBackground() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val display = AndroidDisplayController(activity)
                val bars =
                    WindowCompat.getInsetsController(activity.window, activity.window.decorView)

                display.setDarkTheme(false)
                assertTrue(bars.isAppearanceLightStatusBars)
                assertTrue(bars.isAppearanceLightNavigationBars)

                display.setDarkTheme(true)
                assertFalse(bars.isAppearanceLightStatusBars)
                assertFalse(bars.isAppearanceLightNavigationBars)

                display.setDarkTheme(false)
                display.setConnectionDisplayState(true, ConnectedDisplayMode.StayBright)
                assertFalse(bars.isAppearanceLightStatusBars)
                assertFalse(bars.isAppearanceLightNavigationBars)

                display.setConnectionDisplayState(false, ConnectedDisplayMode.StayBright)
                assertTrue(bars.isAppearanceLightStatusBars)
                assertTrue(bars.isAppearanceLightNavigationBars)
            }
        }
    }
}

package dev.nattle.waystone

import android.content.Context
import android.content.SharedPreferences
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle

/** Owns Android display preferences and the connected-session screen policy. */
internal class AndroidDisplayController(private val activity: ComponentActivity) {
    private val preferences =
        activity.getSharedPreferences("display-settings", Context.MODE_PRIVATE)
    private var isActivityForeground = false
    private var keepScreenOnApplied = false
    private var isDarkTheme = false
    private var isTrackerConnected = false

    var themeStyle: WaystoneThemeStyle = WaystoneThemeStyle.Sleek
        private set

    var themeMode: WaystoneThemeMode = WaystoneThemeMode.System
        private set

    var connectedDisplayMode: ConnectedDisplayMode = ConnectedDisplayMode.StayBright
        private set

    @Suppress("DEPRECATION")
    private val dimScreenWakeLock by lazy {
        (activity.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(
                PowerManager.SCREEN_DIM_WAKE_LOCK,
                "${activity.packageName}:connected-display-dim",
            )
            .apply { setReferenceCounted(false) }
    }

    fun initialize() {
        ensurePreferencesVersion()
        themeStyle = preferences.restoreEnum(THEME_STYLE_KEY, WaystoneThemeStyle.Sleek)
        themeMode = preferences.restoreEnum(THEME_MODE_KEY, WaystoneThemeMode.System)
        connectedDisplayMode =
            preferences.restoreEnum(DISPLAY_MODE_KEY, ConnectedDisplayMode.StayBright)
    }

    fun onStart() {
        isActivityForeground = true
        updateConnectedDisplayPolicy()
    }

    fun onStop() {
        isActivityForeground = false
        updateConnectedDisplayPolicy()
    }

    fun setConnectionDisplayState(
        isConnected: Boolean,
        displayMode: ConnectedDisplayMode,
    ) {
        isTrackerConnected = isConnected
        if (connectedDisplayMode != displayMode) {
            preferences.edit { putString(DISPLAY_MODE_KEY, displayMode.name) }
        }
        connectedDisplayMode = displayMode
        updateSystemBarAppearance()
        updateConnectedDisplayPolicy()
    }

    fun setDarkTheme(isDark: Boolean) {
        isDarkTheme = isDark
        updateSystemBarAppearance()
    }

    fun setThemeStyle(style: WaystoneThemeStyle) {
        if (themeStyle == style) return
        themeStyle = style
        preferences.edit { putString(THEME_STYLE_KEY, style.name) }
        Log.i(TAG, "Theme style persisted: ${style.name}")
    }

    fun setThemeMode(mode: WaystoneThemeMode) {
        if (themeMode == mode) return
        themeMode = mode
        preferences.edit { putString(THEME_MODE_KEY, mode.name) }
        Log.i(TAG, "Theme mode persisted: ${mode.name}")
    }

    private fun ensurePreferencesVersion() {
        when (preferences.all[DISPLAY_SETTINGS_VERSION_KEY]) {
            null ->
                preferences.edit {
                    putInt(DISPLAY_SETTINGS_VERSION_KEY, DISPLAY_SETTINGS_VERSION)
                }
            DISPLAY_SETTINGS_VERSION -> Unit
            else -> {
                preferences.edit {
                    remove(THEME_STYLE_KEY)
                    remove(THEME_MODE_KEY)
                    remove(DISPLAY_MODE_KEY)
                    putInt(DISPLAY_SETTINGS_VERSION_KEY, DISPLAY_SETTINGS_VERSION)
                }
                Log.w(TAG, "Discarded obsolete display preferences")
            }
        }
    }

    private fun updateSystemBarAppearance() {
        val hasDarkSystemBarBackground = isDarkTheme || isTrackerConnected
        val controller =
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = !hasDarkSystemBarBackground
        controller.isAppearanceLightNavigationBars = !hasDarkSystemBarBackground
        Log.d(TAG, "System bar appearance updated: darkBackground=$hasDarkSystemBarBackground")
    }

    private fun updateKeepScreenOnFlag(shouldKeepScreenOn: Boolean) {
        if (shouldKeepScreenOn == keepScreenOnApplied) return
        if (shouldKeepScreenOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        keepScreenOnApplied = shouldKeepScreenOn
        Log.i(TAG, "Keep screen on ${if (shouldKeepScreenOn) "enabled" else "disabled"}")
    }

    private fun updateConnectedDisplayPolicy() {
        val activeMode = connectedDisplayMode.takeIf { isActivityForeground && isTrackerConnected }
        updateKeepScreenOnFlag(activeMode == ConnectedDisplayMode.StayBright)

        val shouldHoldDimWakeLock = activeMode == ConnectedDisplayMode.AllowDimming
        if (shouldHoldDimWakeLock && !dimScreenWakeLock.isHeld) {
            dimScreenWakeLock.acquire(10 * 60 * 1000L /*10 minutes*/)
        } else if (!shouldHoldDimWakeLock && dimScreenWakeLock.isHeld) {
            dimScreenWakeLock.release()
        }
        Log.i(TAG, "Connected display mode applied: ${activeMode?.name ?: "inactive"}")
    }

    private companion object {
        const val TAG = "Waystone"
        const val DISPLAY_MODE_KEY = "connected-display-mode"
        const val THEME_STYLE_KEY = "theme-style"
        const val THEME_MODE_KEY = "theme-mode"
        const val DISPLAY_SETTINGS_VERSION_KEY = "storage-version"
        const val DISPLAY_SETTINGS_VERSION = 1
    }
}

private inline fun <reified T : Enum<T>> SharedPreferences.restoreEnum(key: String, default: T): T {
    val savedName = runCatching { getString(key, null) }.getOrNull() ?: return default
    return enumValues<T>().firstOrNull { it.name == savedName }
        ?: default.also { edit { remove(key) } }
}

package dev.nattle.waystone

import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import platform.Foundation.NSLog
import platform.Foundation.NSUserDefaults

internal class IosAppPreferences(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults
) {
    fun themeStyle(): WaystoneThemeStyle =
        defaults.stringForKey(THEME_STYLE_KEY)?.let { stored ->
            WaystoneThemeStyle.entries.firstOrNull { it.name == stored }
        } ?: WaystoneThemeStyle.Sleek

    fun themeMode(): WaystoneThemeMode =
        defaults.stringForKey(THEME_MODE_KEY)?.let { stored ->
            WaystoneThemeMode.entries.firstOrNull { it.name == stored }
        } ?: WaystoneThemeMode.System

    fun setThemeStyle(style: WaystoneThemeStyle) {
        defaults.setObject(style.name, forKey = THEME_STYLE_KEY)
        NSLog("Waystone: theme style persisted: ${style.name}")
    }

    fun setThemeMode(mode: WaystoneThemeMode) {
        defaults.setObject(mode.name, forKey = THEME_MODE_KEY)
        NSLog("Waystone: theme mode persisted: ${mode.name}")
    }

    fun isOnboardingDismissed(): Boolean = defaults.boolForKey(ONBOARDING_DISMISSED_KEY)

    fun markOnboardingDismissed() {
        defaults.setBool(true, forKey = ONBOARDING_DISMISSED_KEY)
        NSLog("Waystone: first-run onboarding dismissed")
    }

    fun areLeaderboardContributionsEnabled(): Boolean =
        if (defaults.objectForKey(LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY) == null) {
            true
        } else {
            defaults.boolForKey(LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY)
        }

    fun setLeaderboardContributionsEnabled(enabled: Boolean) {
        defaults.setBool(enabled, forKey = LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY)
        NSLog(
            "Waystone: anonymous leaderboard contributions " +
                if (enabled) "enabled" else "disabled"
        )
    }

    private companion object {
        const val THEME_STYLE_KEY = "theme-style"
        const val THEME_MODE_KEY = "theme-mode"
        const val ONBOARDING_DISMISSED_KEY = "onboarding-dismissed"
        const val LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY = "leaderboard-contributions-enabled"
    }
}

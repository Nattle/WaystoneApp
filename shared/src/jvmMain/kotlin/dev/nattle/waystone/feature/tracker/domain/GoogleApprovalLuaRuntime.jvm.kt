package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.logging.createPlatformLogger

internal actual fun createGoogleApprovalLuaRuntime(): LuaPackRuntime? =
    try {
        NativeLuaPackRuntime()
    } catch (error: LinkageError) {
        createPlatformLogger()
            .warn("Native Lua is unavailable for the desktop approval fixture", error)
        null
    }

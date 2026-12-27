package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime

internal actual fun createGoogleApprovalLuaRuntime(): LuaPackRuntime? = NativeLuaPackRuntime()

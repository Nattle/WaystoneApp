package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.TestTimeSource
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal suspend fun assertPopTrackerFrameElapsedSeconds(runtime: LuaPackRuntime) {
    runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
    runtime.execute(
        """
        last_frame_elapsed = -1
        ScriptHost:AddOnFrameHandler('elapsed', function(elapsed)
            assert(type(elapsed) == 'number' and elapsed >= 0, 'elapsed seconds missing')
            last_frame_elapsed = elapsed
        end)
        function frame_elapsed_milliseconds(_) return math.floor(last_frame_elapsed * 1000) end
        PackSanityRunFrame(1.25)
        """
            .trimIndent(),
        "@verification/frame_elapsed.lua",
    )
    assertEquals("", runtime.callString("PackSanityDrainCallbackErrors", ""))
    assertEquals(1250, runtime.callInteger("frame_elapsed_milliseconds", ""))
    runtime.execute("PackSanityRunFrame()", "@verification/startup_frame.lua")
    assertEquals(0, runtime.callInteger("frame_elapsed_milliseconds", ""))
}

@OptIn(ExperimentalTime::class)
internal suspend fun assertPopTrackerFrameTimerOrdering(runtime: LuaPackRuntime) {
    runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
    runtime.execute(
        """
        remaining_seconds, live_checks = 0, 0
        ScriptHost:AddOnFrameHandler('timer', function(elapsed)
            assert(type(elapsed) == 'number' and elapsed >= 0)
            remaining_seconds = math.max(0, remaining_seconds - elapsed)
        end)
        Archipelago:AddClearHandler('timer', function(data) remaining_seconds = data.duration end)
        Archipelago:AddLocationHandler('timer', function()
            if remaining_seconds == 0 then live_checks = live_checks + 1 end
        end)
        function timer_remaining(_) return math.floor(remaining_seconds * 1000) end
        function timer_live_checks(_) return live_checks end
        """
            .trimIndent(),
        "@verification/frame_timer.lua",
    )
    val time = TestTimeSource()
    val session = LuaPackSession(runtime, frameTimeSource = time)
    val data = JsonObject(mapOf("duration" to JsonPrimitive(2)))
    session.beginArchipelagoEventBatch()
    session.dispatchClear(data)
    session.dispatchLocation(1, "connect backlog")
    session.finishArchipelagoEventBatch()
    assertEquals(2000, runtime.callInteger("timer_remaining", ""))
    assertEquals(0, runtime.callInteger("timer_live_checks", ""))
    time += 2100.milliseconds
    session.beginArchipelagoEventBatch()
    session.dispatchLocation(2, "first live check after settle")
    session.finishArchipelagoEventBatch()
    assertEquals(1, runtime.callInteger("timer_live_checks", ""))
    time += 100.seconds
    session.dispatchClear(data)
    assertEquals(
        2000,
        runtime.callInteger("timer_remaining", ""),
        "Disconnected idle time cannot expire new timers",
    )
    session.dispatchLocation(3, "reconnect backlog")
    assertEquals(1, runtime.callInteger("timer_live_checks", ""))
    time += 2100.milliseconds
    session.dispatchLocation(4, "unbatched live check")
    assertEquals(2, runtime.callInteger("timer_live_checks", ""))
    assertEquals(emptyList(), session.drainCallbackErrors())
}

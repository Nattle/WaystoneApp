package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaScriptPathsTest {
    @Test
    fun scriptHostResolvesPackRootPrefixesAndReloadsWithoutFilesystemAccess() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
            runtime.registerModule(
                "scripts/probe",
                "path_load_count = (path_load_count or 0) + 1; return true",
                "@scripts/probe.lua",
            )
            runtime.execute(
                """
                assert(ScriptHost:LoadScript('/scripts/probe.lua'))
                assert(path_load_count == 1)
                assert(ScriptHost:LoadScript('./scripts/probe.lua'))
                assert(path_load_count == 2)
                assert(ScriptHost:LoadScript('///scripts/probe.lua'))
                assert(path_load_count == 3)
                assert(ScriptHost:RunScriptAsync('/scripts/probe.lua', {}, function(result) assert(result) end))
                assert(path_load_count == 4)
                assert(ScriptHost:LoadScript('/SCRIPTS/PROBE.lua'))
                assert(path_load_count == 5)
                assert(not ScriptHost:LoadScript('/etc/passwd'))
                assert(not ScriptHost:LoadScript('../scripts/probe.lua'))
                """
                    .trimIndent(),
                "@verification/script_paths.lua",
            )
        } finally {
            runtime.close()
        }
    }
}

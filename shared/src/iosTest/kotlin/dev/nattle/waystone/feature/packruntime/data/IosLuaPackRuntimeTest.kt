package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.runtime.IosLuaPackRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class IosLuaPackRuntimeTest {
    @Test
    fun loadsNestedLogicUsingPopTrackerLongReadModes() = runTest {
        val runtime = IosLuaPackRuntime()
        try {
            assertPopTrackerLongReadModes(runtime)
        } finally {
            runtime.close()
        }
    }

    @Test
    fun executesLuaAndReturnsTypedResults() {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(
                """
                function is_ready(value) return value == "ready" end
                function count(value) return 42 end
                function label(value) return "Waystone" end
                """
                    .trimIndent(),
                "runtime-test",
            )

            assertTrue(runtime.callBoolean("is_ready", "ready"))
            assertFalse(runtime.callBoolean("is_ready", "waiting"))
            assertEquals(42, runtime.callInteger("count", ""))
            assertEquals("Waystone", runtime.callString("label", ""))
        }
    }

    @Test
    fun preservesEmbeddedNullsAndUnicodeInLuaCalls() {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(
                """
                local expected = "é" .. string.char(0) .. "🎮"
                function matches(value) return value == expected end
                function byte_count(value) return #value end
                function echo(value) return value end
                function label() return expected end
                """
                    .trimIndent(),
                "runtime-string-test",
            )

            val value = "é\u0000🎮"
            assertEquals(value, runtime.callString("label", ""))
            assertEquals(value, runtime.callString("echo", value))
            assertTrue(runtime.callBoolean("matches", value))
            assertEquals(7, runtime.callInteger("byte_count", value))
            assertEquals(0, runtime.callInteger("byte_count", ""))
        }
    }

    @Test
    fun excludesFilesystemLuaApis() {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute("assert(dofile == nil and loadfile == nil)", "sandbox-test")
        }
    }

    @Test
    fun resolvesJsonItemCodesCaseInsensitivelyLikePopTracker() = runTest {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                PackSanityDefine('items.json', [[
                    [{"name":"shadow-medallion","type":"static","codes":"shadow_medallion"}]
                ]], {{'shadow-medallion','shadow-medallion/'}}, {})
                assert(Tracker:AddItems('items.json'))
                Tracker:FindObjectForCode('Shadow_Medallion').BadgeText = 'found'
                assert(Tracker:FindObjectForCode('shadow_medallion').BadgeText == 'found')
                assert(Tracker:ProviderCountForCode('Shadow_Medallion') == 1)
                """
                    .trimIndent(),
                "case-insensitive-code-test",
            )
        }
    }

    @Test
    fun registersBinaryPackFilesWithoutEncodingThemAsLuaSource() {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(
                "pack_files = {}; function PackSanityRegisterPackFile(path, data) pack_files[path] = data end; " +
                    "function pack_file_size(path) return #pack_files[path] end",
                "pack-file-test",
            )

            runtime.registerPackFile("data/rules.json", ByteArray(17 * 1024 * 1024) { 0x61 })

            assertEquals(17 * 1024 * 1024, runtime.callInteger("pack_file_size", "data/rules.json"))
        }
    }

    @Test
    fun keepsSharedCodeProvidersAddressableAndRegistersOnlyLoadedFiles() = runTest {
        assertPopTrackerRegistrationContract { IosLuaPackRuntime() }
    }

    @Test
    fun discoversDynamicallyRegisteredItemsBeforeInitUsesThem() = runTest {
        val archive =
            IosLuaTestArchive(
                mapOf(
                    "manifest.json" to
                        """
                        {"name":"Dynamic registration test","game_name":"Test","package_uid":"dynamic"}
                        """
                            .trimIndent(),
                    "scripts/init.lua" to
                        """
                        local root = "items/options/"
                        Tracker:AddItems(root .. "settings.json")
                        assert(Tracker:FindObjectForCode("preset_01") ~= nil, "preset_01 missing")
                        """
                            .trimIndent(),
                    "items/options/settings.json" to
                        """
                        [
                          {
                            "name": "Preset",
                            "type": "progressive",
                            "allow_disabled": false,
                            "stages": [{"codes": "preset_01"}]
                          }
                        ]
                        """
                            .trimIndent(),
                )
            )
        val loaded =
            LuaTrackerPackageLoader(
                    parser = createWaystonePackParser(),
                    runtimeLoader = LuaPackRuntimeLoader { IosLuaPackRuntime() },
                )
                .load(archive, activeVariantUid = "standard")
                .getOrThrow()

        try {
            assertEquals(setOf("preset_01"), loaded.loadedPackage.items.single().codes)
        } finally {
            loaded.luaSession.close()
        }
    }
}

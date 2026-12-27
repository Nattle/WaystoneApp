package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import java.io.File

abstract class LuaPackRuntimeTestFixture {
    // Loader/session tests need a small archive with two scripts and a rendered item.
    protected val fixture by lazy {
        val file = kotlin.io.path.createTempFile("lua-loader", ".zip").toFile()
        file.deleteOnExit()
        java.util.zip.ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(path: String, content: String) {
                zip.putNextEntry(java.util.zip.ZipEntry(path))
                zip.write(content.encodeToByteArray())
                zip.closeEntry()
            }
            entry(
                "manifest.json",
                """{"name":"Loader","game_name":"Example","package_uid":"loader","variants":{"map_tracker":{"display_name":"Map"}}}""",
            )
            entry("scripts/init.lua", """Tracker:AddItems("items/items.json")""")
            entry("scripts/logic/generate_access.lua", "return true")
            entry("scripts/imports/locations_import.lua", "return {}")
            entry(
                "items/items.json",
                """[{"name":"Dash","type":"toggle","codes":"dash","img":"images/dash.png"}]""",
            )
            entry(
                "layouts/tracker.json",
                """{"tracker_default":{"type":"itemgrid","rows":[["dash"]]}}""",
            )
        }
        file
    }

    protected val packRuntimeFixture =
        File(
            checkNotNull(javaClass.getResource("/fixtures/pack-runtime-mini.zip")) {
                    "Missing bundled pack-runtime fixture"
                }
                .toURI()
        )
}

internal class RecordingLuaPackRuntime : LuaPackRuntime {
    val executedChunks = mutableListOf<Pair<String, String>>()
    val providerCounts = mutableMapOf<String, Int>()
    var booleanResult = false
    var integerResult = 0
    var lastBooleanCall: Pair<String, String>? = null
    var lastIntegerCall: Pair<String, String>? = null
    var lastStringCall: Pair<String, String>? = null
    val stringResults = mutableMapOf<String, String>()
    val stringResultsByCall = mutableMapOf<Pair<String, String>, String>()
    var closed = false

    val refreshEvents = mutableListOf<String>()
    private var refreshActive = false

    override fun beginRefresh(instructionLimit: Long) {
        check(!closed) { "Lua runtime is closed" }
        require(instructionLimit > 0)
        check(!refreshActive) { "Lua refresh already active" }
        refreshActive = true
        refreshEvents += "begin:$instructionLimit"
    }

    override fun endRefresh() {
        check(!closed) { "Lua runtime is closed" }
        check(refreshActive) { "Lua refresh is not active" }
        refreshActive = false
        refreshEvents += "end"
    }

    override fun registerModule(name: String, source: String, chunkName: String) {
        error("Modules should be registered through deferred preloads")
    }

    override fun registerPackFile(path: String, contents: ByteArray) {
        executedChunks +=
            "PackSanityRegisterPackFile(\"$path\", <native bytes>)" to "@packsanity/pack_file.lua"
    }

    override fun execute(source: String, chunkName: String) {
        executedChunks += source to chunkName
    }

    override fun setProviderCount(code: String, count: Int) {
        providerCounts[code] = count
    }

    override fun callBoolean(functionName: String, argument: String): Boolean {
        lastBooleanCall = functionName to argument
        return booleanResult
    }

    override fun callInteger(functionName: String, argument: String): Int {
        lastIntegerCall = functionName to argument
        return integerResult
    }

    override fun callString(functionName: String, argument: String): String {
        lastStringCall = functionName to argument
        return stringResultsByCall[functionName to argument]
            ?: stringResults[functionName].orEmpty()
    }

    override fun close() {
        closed = true
    }
}

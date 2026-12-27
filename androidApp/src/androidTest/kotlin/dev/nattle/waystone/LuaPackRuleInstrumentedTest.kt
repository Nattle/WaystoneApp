package dev.nattle.waystone

import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Manual device verification for every Lua-backed rule in one pack. Pass an Android-visible ZIP
 * path through `packArchive`, for example `/sdcard/Download/ahit-poptracker.zip`.
 */
class LuaPackRuleInstrumentedTest {
    @Test
    fun everyLuaRuleEvaluatesWithoutError() = runBlocking {
        val archivePath =
            InstrumentationRegistry.getArguments().getString("packArchive") ?: return@runBlocking
        val archive = AndroidZipPackageArchive(File(archivePath))
        val parsed = createWaystonePackParser().load(archive).getOrThrow()
        val variantUid =
            parsed.pack.variants.firstOrNull { it.uid == "standard" }?.uid
                ?: parsed.pack.variants.firstOrNull()?.uid
                ?: "standard"
        val loaded = createWaystonePackParser().load(archive, variantUid = variantUid).getOrThrow()
        val session =
            LuaPackRuntimeLoader(runtimeFactory = { NativeLuaPackRuntime() })
                .load(archive, variantUid, loaded)
                .getOrThrow()
        try {
            val failures =
                loaded.luaRuleCodes().sorted().mapNotNull { rule ->
                    runCatching { session.evaluateAccessRuleValue(rule) }
                        .exceptionOrNull()
                        ?.let { "$rule: ${it.message}" }
                }
            assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
        } finally {
            session.close()
        }
    }

    private fun LoadedTrackerPackage.luaRuleCodes(): Set<String> =
        locations.flatMap { it.luaRuleCodes() }.filterTo(mutableSetOf()) { it.matches(LUA_RULE) }

    private fun TrackerLocation.luaRuleCodes(): List<String> = buildList {
        addAll(accessRules.codes())
        addAll(visibilityRules.codes())
        sections.forEach { section ->
            addAll(section.accessRules.codes())
            addAll(section.visibilityRules.codes())
        }
        mapLocations.forEach { location ->
            addAll(location.restrictVisibilityRules.codes())
            addAll(location.forceInvisibilityRules.codes())
        }
        children.forEach { child -> addAll(child.luaRuleCodes()) }
    }

    private fun List<RuleExpression>.codes(): List<String> = flatMap { expression ->
        when (expression) {
            is RuleExpression.And -> expression.terms.map { it.code }
            is RuleExpression.Or ->
                expression.groups.flatMap { group -> group.terms.map { it.code } }
            is RuleExpression.Unsupported -> emptyList()
        }
    }

    private companion object {
        val LUA_RULE = Regex("""^\^?\$[A-Za-z_][A-Za-z0-9_]*(?:\|.+)?""")
    }
}

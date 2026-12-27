package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.json.JsoncNormalizer
import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packruntime.data.LoadedLuaTrackerPackage
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerAction
import dev.nattle.packsanity.feature.packruntime.data.PopTrackerItemGridParser
import dev.nattle.packsanity.feature.packruntime.data.layoutDefinitions
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocationSection
import dev.nattle.packsanity.feature.packruntime.domain.model.modifierOverlayPaths
import dev.nattle.packsanity.feature.packruntime.domain.rules.MarkerState
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import dev.nattle.waystone.feature.tracker.domain.accessibilityPathCodes
import dev.nattle.waystone.feature.tracker.domain.isVisible
import dev.nattle.waystone.feature.tracker.domain.mapNamesForSeed
import dev.nattle.waystone.feature.tracker.domain.resolveLocationAccessibility
import dev.nattle.waystone.feature.tracker.domain.resolveLuaLocationRules
import dev.nattle.waystone.feature.tracker.domain.sectionIds
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.TestTimeSource
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Opt-in real-archive steps; accessibility uses the production parser, Lua session and resolver.
 */
@OptIn(ExperimentalTime::class)
internal suspend fun runReleaseArchiveScenario(
    loaded: LoadedLuaTrackerPackage,
    runtime: LuaPackRuntime,
    archive: PackageArchive,
    variant: String,
    probe: File,
    clock: TestTimeSource?,
) {
    val scenario = PopJson.parseToJsonElement(probe.readText()).jsonObject
    scenario["include"]?.jsonPrimitive?.contentOrNull?.let { relative ->
        val included = File(probe.parentFile, relative).canonicalFile
        require(included.toPath().startsWith(probe.parentFile.canonicalFile.toPath()))
        runtime.execute(
            included.readText().withPackSanityProbeCalls(),
            "@verification/${included.name}",
        )
        assertEquals(emptyList(), loaded.luaSession.drainCallbackErrors(), "Included probe")
    }
    val expressions = buildList {
        fun visit(location: TrackerLocation) {
            addAll(location.accessRules)
            addAll(location.visibilityRules)
            location.sections.forEach {
                addAll(it.accessRules)
                addAll(it.visibilityRules)
            }
            location.children.forEach(::visit)
        }
        loaded.loadedPackage.locations.forEach(::visit)
    }
    val codes =
        expressions
            .flatMap { expression ->
                when (expression) {
                    is RuleExpression.And -> expression.terms.map { it.code }
                    is RuleExpression.Or ->
                        expression.groups.flatMap { group -> group.terms.map { it.code } }
                    is RuleExpression.Unsupported -> emptyList()
                }
            }
            .toSet()
    val lua = codes.filterTo(mutableSetOf()) { it.startsWith("$") || it.startsWith("^$") }
    val providers = codes.filterTo(mutableSetOf()) { it !in lua && !it.startsWith("@") }
    val evaluator = RuleEvaluator()
    val locationsByPath = mutableMapOf<String, TrackerLocation>()
    val sectionsByPath = mutableMapOf<String, TrackerLocationSection>()
    val declaredPaths = buildSet {
        fun visit(location: TrackerLocation, parent: List<String>) {
            val path = parent + location.name
            addAll(path.accessibilityPathCodes())
            path.accessibilityPathCodes().forEach { locationsByPath[it] = location }
            location.sections.forEach { section ->
                val paths =
                    (path + section.name).accessibilityPathCodes() +
                        listOfNotNull(section.ref?.let { "@${it.removePrefix("@")}" })
                addAll(paths)
                paths.forEach { sectionsByPath[it] = section }
            }
            location.children.forEach { visit(it, path) }
        }
        loaded.loadedPackage.locations.forEach { visit(it, emptyList()) }
    }
    val callbackErrors = mutableListOf<String>()
    (scenario["rule_cases"] as? JsonArray).orEmpty().forEach { element ->
        val expected = element.jsonObject
        val path = expected.getValue("path").jsonPrimitive.content
        val rules =
            if (expected["section"]?.jsonPrimitive?.content == "true") {
                assertNotNull(sectionsByPath[path], path).accessRules
            } else {
                assertNotNull(locationsByPath[path], path).accessRules
            }
        val inventory =
            expected.getValue("inventory").jsonObject.mapValues { it.value.jsonPrimitive.int }
        assertEquals(
            MarkerState.valueOf(expected.getValue("state").jsonPrimitive.content),
            evaluator.evaluate(rules, inventory),
            "${expected.getValue("label").jsonPrimitive.content}: $rules",
        )
    }
    (scenario["item_stages"] as? JsonArray).orEmpty().forEach { element ->
        val expected = element.jsonObject
        val code = expected.getValue("code").jsonPrimitive.content
        val item = assertNotNull(loaded.loadedPackage.items.find { code in it.codes }, code)
        val stage = item.stages[expected.getValue("stage").jsonPrimitive.int]
        assertEquals(expected.getValue("image").jsonPrimitive.content, stage.imagePath, code)
        val overlays = (expected.getValue("overlays") as JsonArray).map { it.jsonPrimitive.content }
        assertEquals(overlays, stage.imageModifiers.modifierOverlayPaths(), "$code overlays")
        assertEquals(
            overlays,
            stage.disabledImageModifiers.modifierOverlayPaths(),
            "$code disabled overlays",
        )
        assertTrue(
            stage.disabledImageModifiers.orEmpty().contains("@disabled"),
            "$code disabled filter",
        )
        for (path in listOfNotNull(stage.imagePath) + overlays) {
            assertTrue(archive.exists(path, variant), "$code asset $path")
        }
    }
    (scenario["layout_codes"] as? JsonArray).orEmpty().forEach { element ->
        val code = element.jsonPrimitive.content
        assertTrue(
            loaded.loadedPackage.itemLayoutGroups.any { group ->
                group.rows.any { row -> row.any { it.equals(code, ignoreCase = true) } }
            },
            "$code appears in selected item layout",
        )
    }
    (scenario["map_assets"] as? JsonObject).orEmpty().forEach { (name, image) ->
        val map = assertNotNull(loaded.loadedPackage.maps.find { it.name == name }, name)
        val path = image.jsonPrimitive.content
        assertEquals(path, map.imagePath, "$name map image")
        assertTrue(archive.exists(path, variant), "$name map image exists in archive")
        fun includesMap(
            view: dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
        ): Boolean = name in view.mapNames || view.children.any(::includesMap)
        assertTrue(loaded.loadedPackage.mapViews.any(::includesMap), "$name map navigation")
    }
    (scenario["markers"] as? JsonObject).orEmpty().forEach { (path, element) ->
        val location = assertNotNull(locationsByPath[path], path)
        val expected = element.jsonObject
        val marker =
            assertNotNull(
                location.mapLocations.find {
                    it.mapName == expected.getValue("map").jsonPrimitive.content &&
                        it.xPx == expected.getValue("x").jsonPrimitive.int &&
                        it.yPx == expected.getValue("y").jsonPrimitive.int
                },
                "$path marker",
            )
        expected["restrict_rules_count"]?.let {
            assertEquals(
                it.jsonPrimitive.int,
                marker.restrictVisibilityRules.size,
                "$path restrictions",
            )
        }
        expected["resolved_sections"]?.let { count ->
            assertEquals(
                count.jsonPrimitive.int,
                location.sections.count { it.isReferenceResolved },
                "$path resolved sections",
            )
        }
        (expected["canonical_sections"] as? JsonObject).orEmpty().forEach { (name, value) ->
            val canonical = value.jsonObject
            val target =
                assertNotNull(sectionsByPath[canonical.getValue("path").jsonPrimitive.content])
            val alias =
                assertNotNull(
                    location.sections.singleOrNull { it.name == name },
                    "$path / $name: ${location.sections.map { it.name }}",
                )
            assertTrue(alias.isReferenceResolved, "$path / $name reference resolved")
            assertEquals(target.fullId, alias.fullId, "$path / $name canonical identity")
            assertEquals(
                target.mappedLocationIds,
                alias.mappedLocationIds,
                "$path / $name server IDs",
            )
            canonical["location_id"]?.let { id ->
                assertTrue(
                    id.jsonPrimitive.long in alias.mappedLocationIds,
                    "$path / $name server ID",
                )
            }
        }
        expected["canonical_section"]?.let { canonical ->
            val target = assertNotNull(sectionsByPath[canonical.jsonPrimitive.content])
            val alias = location.sections.single()
            assertTrue(alias.isReferenceResolved, "$path reference resolved")
            assertEquals(target.fullId, alias.fullId, "$path canonical identity")
            assertEquals(target.mappedLocationIds, alias.mappedLocationIds, "$path server IDs")
            expected["location_id"]?.let { id ->
                assertTrue(id.jsonPrimitive.long in alias.mappedLocationIds, "$path server ID")
            }
        }
    }
    (scenario["projected_markers"] as? JsonArray).orEmpty().forEach { element ->
        val expected = element.jsonObject
        val map = expected.getValue("map").jsonPrimitive.content
        val content =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file =
                                    AppFileRef(
                                        "verification.zip",
                                        "verification.zip",
                                        "/verification.zip",
                                    ),
                                loadedPackage = loaded.loadedPackage,
                                mapImageAssets = emptyMap(),
                            ),
                        selectedMapName = map,
                    )
                )
                .contentState
        val label = expected.getValue("label").jsonPrimitive.content
        val marker =
            assertNotNull(content.markers.singleOrNull { it.label == label }, "$map / $label")
        assertEquals(expected.getValue("x").jsonPrimitive.int, marker.xPx, "$label x")
        assertEquals(expected.getValue("y").jsonPrimitive.int, marker.yPx, "$label y")
        val section = expected.getValue("section").jsonPrimitive.content
        assertTrue(
            marker.segments.any { it.label == section },
            "$label / $section: ${marker.segments.map { it.label }}",
        )
    }
    (scenario["steps"] as? JsonArray).orEmpty().forEachIndexed { index, element ->
        val step = element.jsonObject
        val variants = step["variants"] as? JsonArray
        if (variants != null && variants.none { it.jsonPrimitive.content == variant })
            return@forEachIndexed
        val label = step["label"]?.jsonPrimitive?.contentOrNull ?: "step $index"
        (step["presentation"] as? JsonObject)?.let { expected ->
            expected["map_view_count"]?.let {
                assertEquals(
                    it.jsonPrimitive.int,
                    loaded.loadedPackage.mapViews.size,
                    "$label map views",
                )
            }
            expected["has_available_maps"]?.let {
                assertEquals(
                    it.jsonPrimitive.content.toBooleanStrict(),
                    loaded.loadedPackage.mapNamesForSeed(null).isNotEmpty(),
                    "$label available maps",
                )
            }
        }
        step["advance_ms"]?.let {
            assertNotNull(clock).plusAssign(it.jsonPrimitive.long.milliseconds)
        }
        val batch = step["batch"]?.jsonPrimitive?.content == "true"
        if (batch) loaded.luaSession.beginArchipelagoEventBatch()
        try {
            step["clear"]?.let(loaded.luaSession::dispatchClear)
            step["item_action"]?.jsonObject?.let {
                loaded.luaSession.changeItemState(
                    it.getValue("code").jsonPrimitive.content,
                    LuaTrackerAction.valueOf(it.getValue("action").jsonPrimitive.content),
                )
            }
            step["lua"]?.jsonPrimitive?.contentOrNull?.let {
                runtime.execute(it.withPackSanityProbeCalls(), "@verification/${probe.name}/$index")
            }
            step["item"]?.jsonObject?.let { item ->
                loaded.luaSession.dispatchItem(
                    item.getValue("index").jsonPrimitive.int,
                    item.getValue("id").jsonPrimitive.long,
                    item.getValue("name").jsonPrimitive.content,
                    item.getValue("player").jsonPrimitive.int,
                )
            }
            step["location"]?.jsonObject?.let { location ->
                loaded.luaSession.dispatchLocation(
                    location.getValue("id").jsonPrimitive.long,
                    location["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                )
            }
        } finally {
            if (batch) loaded.luaSession.finishArchipelagoEventBatch()
        }
        loaded.luaSession.runFrame()
        callbackErrors += loaded.luaSession.drainCallbackErrors().map { "$label: $it" }
        val values =
            loaded.loadedPackage.resolveLuaLocationRules(
                loaded.luaSession,
                emptyMap(),
                lua,
                providers,
                evaluator,
                NoOpPopLogger,
            )
        val resolved = loaded.loadedPackage.resolveLocationAccessibility(values, evaluator)
        (step["projected_settings"] as? JsonObject)?.let { expected ->
            val items = loaded.loadedPackage.items
            val state =
                TrackerDomainState(
                    loadedPackage =
                        ImportedTrackerPackage(
                            file =
                                AppFileRef(
                                    "verification.zip",
                                    "verification.zip",
                                    "/verification.zip",
                                ),
                            loadedPackage = loaded.loadedPackage,
                            mapImageAssets = emptyMap(),
                            luaSession = loaded.luaSession,
                        ),
                    luaRuleValues = values,
                    luaItemStates =
                        loaded.luaSession.itemStates(items.mapTo(mutableSetOf()) { it.id }),
                )
            val groups = TrackerReducer().reduce(state).contentState.itemGroups
            val settings =
                groups
                    .filter { it.isPackSettings }
                    .flatMap {
                        it.grid?.cells?.mapNotNull { cell -> cell.item } ?: it.rows.flatten()
                    }
            expected.forEach { (code, active) ->
                val item =
                    assertNotNull(items.firstOrNull { code in it.codes }, "$label: item $code")
                val projected =
                    assertNotNull(
                        settings.firstOrNull { it.id == item.id },
                        "$label: setting $code",
                    )
                assertEquals(
                    active.jsonPrimitive.content.toBooleanStrict(),
                    projected.isActive,
                    "$label: setting $code active",
                )
            }
            ((step["settings_only"] as? JsonArray).orEmpty() +
                    (step["ordinary_absent"] as? JsonArray).orEmpty())
                .forEach { element ->
                    val code = element.jsonPrimitive.content
                    val item =
                        assertNotNull(items.firstOrNull { code in it.codes }, "$label: item $code")
                    val ordinary =
                        groups
                            .filterNot { it.isPackSettings }
                            .flatMap {
                                it.grid?.cells?.mapNotNull { cell -> cell.item }
                                    ?: it.rows.flatten()
                            }
                    assertTrue(ordinary.none { it.id == item.id }, "$label: $code outside settings")
                }
        }
        (step["projected_sections"] as? JsonArray).orEmpty().forEach { element ->
            val expected = element.jsonObject
            val projectionVariants = expected["variants"] as? JsonArray
            if (
                projectionVariants != null &&
                    projectionVariants.none { it.jsonPrimitive.content == variant }
            )
                return@forEach
            val map = expected.getValue("map").jsonPrimitive.content
            val markerLabel = expected["marker"]?.jsonPrimitive?.contentOrNull
            val sectionLabel = expected.getValue("section").jsonPrimitive.content
            val content =
                TrackerReducer()
                    .reduce(
                        TrackerDomainState(
                            loadedPackage =
                                ImportedTrackerPackage(
                                    file =
                                        AppFileRef(
                                            "verification.zip",
                                            "verification.zip",
                                            "/verification.zip",
                                        ),
                                    loadedPackage = loaded.loadedPackage,
                                    mapImageAssets = emptyMap(),
                                    luaSession = loaded.luaSession,
                                ),
                            selectedMapName = map,
                            luaRuleValues = values,
                            luaItemStates =
                                if (expected["item_snapshot"]?.jsonPrimitive?.content == "true")
                                    loaded.luaSession.itemStates(
                                        loaded.loadedPackage.items.mapTo(mutableSetOf()) { it.id }
                                    )
                                else emptyMap(),
                            luaLocationStates =
                                if (expected["location_snapshot"]?.jsonPrimitive?.content == "true")
                                    loaded.luaSession.locationStates(
                                        loaded.loadedPackage.locations.sectionIds()
                                    )
                                else emptyMap(),
                        )
                    )
                    .contentState
            val candidate =
                content.markers.singleOrNull {
                    if (markerLabel != null) it.label == markerLabel
                    else
                        it.xPx == expected.getValue("x").jsonPrimitive.int &&
                            it.yPx == expected.getValue("y").jsonPrimitive.int
                }
            if (expected["visible"]?.jsonPrimitive?.content == "false") {
                assertTrue(
                    candidate == null || candidate.segments.none { it.label == sectionLabel },
                    "$label: $sectionLabel remains visible",
                )
                return@forEach
            }
            val marker = assertNotNull(candidate, "$label: $markerLabel / $map")
            (expected["hosted_groups"] as? JsonObject).orEmpty().forEach { (groupName, code) ->
                val group =
                    assertNotNull(
                        marker.hostedItemGroups.singleOrNull { it.label == groupName },
                        "$label: hosted $groupName",
                    )
                assertTrue(
                    group.items.any { it.id == code.jsonPrimitive.content },
                    "$label: $groupName item",
                )
            }
            (expected["hosted_active"] as? JsonObject).orEmpty().forEach { (groupName, active) ->
                val group =
                    assertNotNull(
                        marker.hostedItemGroups.singleOrNull { it.label == groupName },
                        "$label: hosted $groupName",
                    )
                assertEquals(
                    active.jsonPrimitive.content.toBooleanStrict(),
                    group.items.single().isActive,
                    "$label: hosted $groupName active",
                )
            }
            val section =
                assertNotNull(
                    marker.segments.singleOrNull { it.label == sectionLabel },
                    "$label: $markerLabel / $sectionLabel",
                )
            assertEquals(
                TrackerCheckStateViewState.valueOf(
                    expected.getValue("state").jsonPrimitive.content
                ),
                section.state,
                "$label: $sectionLabel",
            )
        }
        (step["accessibility"] as? JsonObject).orEmpty().forEach { (path, expected) ->
            assertTrue(path in declaredPaths, "$label: original archive does not declare $path")
            assertEquals(expected.jsonPrimitive.int, resolved[path] ?: 0, "$label: $path")
        }
        (step["visibility"] as? JsonObject).orEmpty().forEach { (path, expected) ->
            val location = assertNotNull(locationsByPath[path], "$label: $path")
            assertEquals(
                expected.jsonPrimitive.content.toBooleanStrict(),
                location.visibilityRules.isVisible(values + resolved, evaluator),
                "$label visibility: $path",
            )
        }
        (step["section_visibility"] as? JsonObject).orEmpty().forEach { (path, expected) ->
            val section = assertNotNull(sectionsByPath[path], "$label section: $path")
            assertEquals(
                expected.jsonPrimitive.content.toBooleanStrict(),
                section.visibilityRules.isVisible(values + resolved, evaluator),
                "$label section visibility: $path",
            )
        }
        callbackErrors +=
            loaded.luaSession.drainCallbackErrors().map { "$label after access mirror: $it" }
        (step["ui_hints"] as? JsonArray)?.let { expected ->
            assertEquals(
                expected.map { pair ->
                    val values = pair as JsonArray
                    values[0].jsonPrimitive.content to values[1].jsonPrimitive.content
                },
                loaded.luaSession.drainUiHints(),
                "$label UI hints",
            )
        }
        println("Validated scenario step: $label")
    }
    (scenario["shapes"] as? JsonObject).orEmpty().forEach { (shapeName, expectedElement) ->
        val shape = MapMarkerShape.valueOf(shapeName)
        val expected = expectedElement.jsonObject
        val locations = locationsByPath.values.distinctBy { it.id }
        val matching = locations.flatMap { location ->
            location.mapLocations
                .filter { marker ->
                    (marker.shape
                        ?: loaded.loadedPackage.maps
                            .find { it.name == marker.mapName }
                            ?.defaultShape
                        ?: MapMarkerShape.Rect) == shape
                }
                .map { location }
        }
        assertEquals(
            expected.getValue("markers").jsonPrimitive.int,
            matching.size,
            "$shape markers",
        )
        expected["sections"]?.let {
            assertEquals(
                it.jsonPrimitive.int,
                matching.sumOf { it.sections.size },
                "$shape sections",
            )
        }
        expected["max_sections"]?.let { bound ->
            assertTrue(
                matching.all { it.sections.size <= bound.jsonPrimitive.int },
                "$shape grouped sections",
            )
        }
    }
    (scenario["grids"] as? JsonArray).orEmpty().forEach { element ->
        val grid = element.jsonObject
        val path = grid.getValue("path").jsonPrimitive.content
        val source = assertNotNull(archive.readText(path, variant))
        val document = PopJson.parseToJsonElement(JsoncNormalizer().normalize(source).getOrThrow())
        val definitions = layoutDefinitions(listOf(document))
        val name = grid.getValue("definition").jsonPrimitive.content
        val parsed =
            assertNotNull(PopTrackerItemGridParser(definitions).parse(definitions[name]), name)
        assertTrue(parsed.cells.isNotEmpty(), "$name cells")
        assertTrue(
            parsed.cells.all { it.width == grid.getValue("width").jsonPrimitive.int },
            "$name width",
        )
        assertTrue(
            parsed.cells.all { it.height == grid.getValue("height").jsonPrimitive.int },
            "$name height",
        )
        if (grid["lua_items"]?.jsonPrimitive?.content != "true") {
            assertTrue(
                parsed.cells
                    .filter { it.code.isNotBlank() }
                    .all { cell -> loaded.loadedPackage.items.any { cell.code in it.codes } },
                "$name controls resolve to loaded items",
            )
        }
    }
    (scenario["view_layout_codes"] as? JsonArray)?.let { expected ->
        val codes = expected.mapTo(mutableSetOf()) { it.jsonPrimitive.content }
        val hosted = loaded.luaSession.hostedItems(codes)
        val content =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file =
                                    AppFileRef(
                                        "verification.zip",
                                        "verification.zip",
                                        "/verification.zip",
                                    ),
                                loadedPackage = loaded.loadedPackage,
                            ),
                        luaHostedItems = hosted,
                    )
                )
                .contentState
        val visibleItems =
            content.itemGroups.flatMap { group ->
                group.grid?.cells?.mapNotNull { it.item } ?: group.rows.flatten()
            }
        codes.forEach { code ->
            assertEquals(1, visibleItems.count { it.id == code }, "$code projected items")
        }
        (scenario["view_layout_overlays"] as? JsonObject).orEmpty().forEach { (code, text) ->
            assertEquals(
                text.jsonPrimitive.content,
                visibleItems.single { it.id == code }.overlayText,
                "$code badge text",
            )
        }
    }
    assertEquals(emptyList(), callbackErrors, "Callback diagnostics observed during real scenario")
}

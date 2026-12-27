package dev.nattle.waystone.feature.packruntime.data

import androidx.compose.ui.geometry.Offset
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.decodeHintArgument
import dev.nattle.packsanity.feature.packruntime.data.packMarkerIntValueOrNull
import dev.nattle.packsanity.feature.packruntime.data.toPackMarkerOrientation
import dev.nattle.packsanity.feature.packruntime.domain.model.*
import dev.nattle.waystone.feature.tracker.ui.markerVertices
import kotlin.test.*
import kotlinx.coroutines.test.runTest

class PopTracker036GeometryTest {
    @Test
    fun hintFramingPreservesStandardAndAndroidModifiedUtf8() {
        assertEquals("🚀", decodeHintArgument("f09f9a80"))
        assertEquals("🚀", decodeHintArgument("eda0bdedba80"))
        assertEquals("\u0000", decodeHintArgument("c080"))
        assertEquals("\u0000", decodeHintArgument("00"))
        assertEquals(null, decodeHintArgument("f09"))
        assertEquals(null, decodeHintArgument("zz"))
    }

    @Test
    fun preservesLegacySizingUnlessThePackRequestsNewFields() {
        val point = location()
        assertFalse(
            point.usesPopTracker036Geometry(
                TrackerMap("map", null, defaultShape = MapMarkerShape.Trapezoid)
            )
        )
        assertTrue(point.copy(shape = MapMarkerShape.Triangle).usesPopTracker036Geometry(null))
        assertTrue(
            point.copy(orientation = MapMarkerOrientation.North).usesPopTracker036Geometry(null)
        )
        assertTrue(
            point.usesPopTracker036Geometry(TrackerMap("map", null, defaultBorderStrengthPx = 0))
        )
        assertEquals(null, "unknown".toPackMarkerOrientation())
        assertEquals(null, kotlinx.serialization.json.JsonPrimitive(1.5).packMarkerIntValueOrNull())
        assertEquals(3, kotlinx.serialization.json.JsonPrimitive(" 3").packMarkerIntValueOrNull())
        assertEquals(
            null,
            kotlinx.serialization.json.JsonPrimitive("3 ").packMarkerIntValueOrNull(),
        )
    }

    private fun location() = MapLocation("map", 0, 0, null, null, null, emptyList(), emptyList())

    @Test
    fun borderPrecedenceUsesTheFinalShapeAndRetainsFractionalWidths() {
        val map =
            TrackerMap(
                "map",
                null,
                defaultBorderThicknessPx = 7,
                defaultBorderStrengthPx = 3,
                defaultShape = MapMarkerShape.Triangle,
            )
        val base = location()
        assertEquals(3f * 2.23606797749979f, base.resolvedBorderThickness(map))
        assertEquals(2f, base.copy(borderThicknessPx = 2).resolvedBorderThickness(map))
        assertEquals(
            1.41421356237310f,
            base
                .copy(shape = MapMarkerShape.Diamond, borderThicknessPx = 2, borderStrengthPx = 1)
                .resolvedBorderThickness(map),
        )
        assertEquals(
            3f * 2.23606797749979f,
            base.copy(borderThicknessPx = -1, borderStrengthPx = -1).resolvedBorderThickness(map),
        )
        assertEquals(0f, base.copy(borderStrengthPx = 0).resolvedBorderThickness(map))
        assertEquals(
            7f,
            base
                .copy(borderThicknessPx = -1)
                .resolvedBorderThickness(map.copy(defaultBorderStrengthPx = -1)),
        )
        assertEquals(
            1.18046042171637f,
            base
                .copy(shape = MapMarkerShape.Trapezoid, borderStrengthPx = 1)
                .resolvedBorderThickness(map),
        )
    }

    @Test
    fun rotatesAsymmetricShapesAndPreservesRectAndDiamond() {
        for (shape in MapMarkerShape.entries) {
            val north = markerVertices(shape, 10f, 2f)
            for (orientation in MapMarkerOrientation.entries) {
                val expected =
                    if (shape in listOf(MapMarkerShape.Rect, MapMarkerShape.Diamond)) north
                    else
                        north.map { p ->
                            when (orientation) {
                                MapMarkerOrientation.North -> p
                                MapMarkerOrientation.South -> Offset(-p.x, -p.y)
                                MapMarkerOrientation.East -> Offset(-p.y, p.x)
                                MapMarkerOrientation.West -> Offset(p.y, -p.x)
                            }
                        }
                assertEquals(
                    expected,
                    markerVertices(shape, 10f, 2f, orientation),
                    "$shape $orientation",
                )
            }
        }
        assertEquals(
            listOf(Offset(0f, -10f), Offset(10f, 10f), Offset(-10f, 10f)),
            markerVertices(MapMarkerShape.Triangle, 10f),
        )
        assertEquals(
            listOf(Offset(0f, -9f), Offset(9f, 9f), Offset(0f, 3f), Offset(-9f, 9f)),
            markerVertices(MapMarkerShape.ConcaveKite, 9f),
        )
        assertEquals(
            Offset(-6f, -10f),
            markerVertices(MapMarkerShape.Trapezoid, 10f, legacyTrapezoid = true).first(),
        )
        assertEquals(-20f / 3f, markerVertices(MapMarkerShape.Trapezoid, 10f).first().x, 0.00001f)
    }

    @Test
    fun originalBorderFormulasKeepTheFillExtentAndExtrudeOutward() {
        assertEquals(Offset(-12f, -12f), markerVertices(MapMarkerShape.Rect, 10f, 2f).first())
        assertEquals(Offset(0f, -12f), markerVertices(MapMarkerShape.Triangle, 10f, 2f).first())
        val kite = markerVertices(MapMarkerShape.ConcaveKite, 9f, 3f)
        assertEquals(12f, kite[1].y)
        assertTrue(kite[0].y < -9f)
        assertTrue(kite[2].y > 3f)
        for (shape in MapMarkerShape.entries) assertEquals(
            markerVertices(shape, 9f),
            markerVertices(shape, 9f, 0f),
        )
    }

    @Test
    fun parsesMapDefaultsAndLocationOverridesWithoutDroppingMetadata() = runTest {
        val archive =
            ParserTestArchive(
                mapOf(
                    "manifest.json" to
                        """{"package_uid":"036","min_poptracker_version":"0.36.0"}""",
                    "maps/maps.json" to
                        """[{"name":"map","img":"","location_shape":"triangle","location_orientation":"west","location_border_strength":" 3"}]""",
                    "locations/checks.json" to
                        """[{"name":"Room","map_locations":[{"map":"map","x":4,"y":8,"shape":"concave_kite","orientation":"east","border_strength":2,"border_thickness":9}],"sections":[{"name":"Chest","item_count":1}]}]""",
                )
            )
        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        assertEquals("0.36.0", loaded.pack.minPopTrackerVersion)
        val map = loaded.maps.single()
        assertEquals(MapMarkerOrientation.West, map.defaultOrientation)
        assertEquals(3, map.defaultBorderStrengthPx)
        val point = loaded.locations.single().mapLocations.single()
        assertEquals(MapMarkerShape.ConcaveKite, point.shape)
        assertEquals(MapMarkerOrientation.East, point.orientation)
        assertEquals(2f * 2.92080962648189f, point.resolvedBorderThickness(map))
        val view =
            dev.nattle.waystone.feature.tracker.domain
                .TrackerReducer()
                .reduce(
                    dev.nattle.waystone.feature.tracker.domain.TrackerDomainState(
                        selectedMapName = "map",
                        loadedPackage =
                            dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage(
                                file =
                                    dev.nattle.waystone.core.files.AppFileRef(
                                        "fixture",
                                        "fixture.zip",
                                        "fixture",
                                    ),
                                loadedPackage = loaded,
                            ),
                    )
                )
        val marker = view.contentState.markers.single()
        assertEquals(MapMarkerShape.ConcaveKite, marker.shape)
        assertEquals(MapMarkerOrientation.East, marker.orientation)
        assertEquals(2f * 2.92080962648189f, marker.resolvedBorderThicknessPx)
    }
}

package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class LuaMapMarkerHintTest {
    @Test
    fun parsesJsonMarkerSetInPopTrackerImageCoordinates() {
        val update =
            parseLuaMapMarkerHint(
                "MapMarker Crater",
                """{"id":"player","x":321.5,"y":654.25,"label":"Player 1","appearance":{"type":"diamond","color":"#80402010"}}""",
            )

        assertIs<LuaMapMarkerUpdate.Set>(update)
        assertEquals("Crater", update.marker.mapName)
        assertEquals("player", update.marker.markerId)
        assertEquals(321.5, update.marker.xPx)
        assertEquals(654.25, update.marker.yPx)
        assertEquals("Player 1", update.marker.label)
        assertEquals(
            LuaMapMarkerAppearance.Diamond(0x8040_2010L),
            update.marker.appearance,
        )
    }

    @Test
    fun parsesMarkerRemovalAndNormalizesMapInstanceSuffix() {
        val update =
            parseLuaMapMarkerHint("MapMarker Crater[1]", """{"id":"player","remove":true}""")

        assertEquals(
            LuaMapMarkerUpdate.Remove("Crater\u001fplayer"),
            update,
        )
    }

    @Test
    fun rejectsMalformedAndNonFiniteMarkerPayloads() {
        assertNull(parseLuaMapMarkerHint("MapMarker Crater", "player,not-a-number,2"))
        assertNull(
            parseLuaMapMarkerHint(
                "MapMarker Crater",
                """{"id":"player","x":1,"y":2,"label":false}""",
            )
        )
        assertNull(
            parseLuaMapMarkerHint(
                "MapMarker Crater",
                """{"id":"player","x":1,"y":2,"appearance":{"type":"circle"}}""",
            )
        )
        assertNull(
            parseLuaMapMarkerHint("MapMarker Crater", """{"id":"player","remove":true,"x":1}""")
        )
        assertNull(parseLuaMapMarkerHint("Pan Crater", """{"id":"player","x":1,"y":2}"""))
    }

    @Test
    fun parsesIconAppearanceWithDefaultAndExplicitSizes() {
        val defaultSize =
            parseLuaMapMarkerHint(
                "MapMarker Crater",
                """{"id":"player","x":1,"y":2,"appearance":{"type":"icon","path":"images/player.png"}}""",
            )
        val explicitSize =
            parseLuaMapMarkerHint(
                "MapMarker Crater",
                """{"id":"player","x":1,"y":2,"appearance":{"type":"icon","path":"images/player.png","size":24}}""",
            )

        assertEquals(
            LuaMapMarkerAppearance.Icon("images/player.png", 16),
            assertIs<LuaMapMarkerUpdate.Set>(defaultSize).marker.appearance,
        )
        assertEquals(
            LuaMapMarkerAppearance.Icon("images/player.png", 24),
            assertIs<LuaMapMarkerUpdate.Set>(explicitSize).marker.appearance,
        )
    }
}

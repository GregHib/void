package content.area.troll_country.god_wars_dungeon

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GodwarsDoorsTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("armadyl,Armadyl", "bandos,Bandos", "saradomin,Saradomin", "zamorak,Zamorak")
    fun `Big doors take forty kills`(god: String, name: String) {
        val door = door(god)
        val outside = Areas["${god}_entrance"].toList().first { it.distanceTo(door.tile) <= 1 }
        val player = createPlayer(outside)
        player["${god}_killcount"] = 39

        player.objectOption(door, "Open")
        tick(5)
        assertTrue(player.containsMessage("This door is locked by the power of $name. You will need to kill at least 40 of his followers before the door will open."))
        assertEquals(outside, player.tile)

        player["${god}_killcount"] = 41
        player.objectOption(door, "Open")
        tick(5)
        assertTrue(player.containsMessage("The door devours the life-force of 40 followers of $name that you have slain."))
        assertTrue(player.tile in Areas["${god}_chamber"])
        assertEquals(1, player["${god}_killcount", 0])
    }

    private fun door(god: String): GameObject {
        for (tile in Areas["${god}_entrance"]) {
            for (near in tile.toCuboid(1)) {
                return GameObjects.findOrNull(near, "big_door_${god}_closed") ?: continue
            }
        }
        throw IllegalStateException("No door found for $god.")
    }
}

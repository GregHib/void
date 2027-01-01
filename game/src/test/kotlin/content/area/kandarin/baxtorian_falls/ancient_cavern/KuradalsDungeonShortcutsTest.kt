package content.area.kandarin.baxtorian_falls.ancient_cavern

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class KuradalsDungeonShortcutsTest : WorldTest() {

    private data class Shortcut(val id: String, val option: String, val tile: Tile, val level: Int, val start: Tile, val end: Tile)

    private val shortcuts = listOf(
        Shortcut("kuradal_dungeon_gap", "Run-across", Tile(1641, 5261), 90, Tile(1641, 5260), Tile(1641, 5268)),
        Shortcut("kuradal_dungeon_gap", "Run-across", Tile(1641, 5267), 90, Tile(1641, 5268), Tile(1641, 5260)),
        Shortcut("kuradal_dungeon_low_wall", "Climb-over", Tile(1633, 5293), 86, Tile(1633, 5292), Tile(1633, 5294)),
        Shortcut("kuradal_dungeon_low_wall", "Climb-over", Tile(1633, 5293), 86, Tile(1633, 5294), Tile(1633, 5292)),
        Shortcut("kuradal_dungeon_low_wall_east", "Climb-over", Tile(1634, 5293), 86, Tile(1633, 5292), Tile(1633, 5294)),
        Shortcut("kuradal_dungeon_low_wall_east", "Climb-over", Tile(1634, 5293), 86, Tile(1633, 5294), Tile(1633, 5292)),
        Shortcut("kuradal_dungeon_low_wall_west", "Climb-over", Tile(1632, 5293), 86, Tile(1633, 5292), Tile(1633, 5294)),
        Shortcut("kuradal_dungeon_low_wall_west", "Climb-over", Tile(1632, 5293), 86, Tile(1633, 5294), Tile(1633, 5292)),
    )

    @TestFactory
    fun `Use shortcut`() = shortcuts.map { (id, option, tile, level, start, end) ->
        dynamicTest("$option $id from $start") {
            val player = createPlayer(start)
            player.levels.set(Skill.Agility, level)

            player.objectOption(GameObjects.find(tile, id), option)
            tick(8)

            assertEquals(end, player.tile)
            assertEquals(6.0, player.experience.get(Skill.Agility))
        }
    }

    @TestFactory
    fun `Walk up to low wall and climb it`() = listOf("" to 1633, "_east" to 1634, "_west" to 1632).map { (side, x) ->
        dynamicTest("Walk up to kuradal_dungeon_low_wall$side") {
            val player = createPlayer(Tile(1633, 5287))
            player.levels.set(Skill.Agility, 86)

            player.objectOption(GameObjects.find(Tile(x, 5293), "kuradal_dungeon_low_wall$side"), "Climb-over")
            tick(15)

            assertEquals(Tile(1633, 5294), player.tile)
        }
    }

    @TestFactory
    fun `Can't use shortcut without level`() = shortcuts.map { (id, option, tile, level, start) ->
        dynamicTest("Can't $option $id from $start without level $level") {
            val player = createPlayer(start)
            player.levels.set(Skill.Agility, level - 1)

            player.objectOption(GameObjects.find(tile, id), option)
            tick(8)

            assertTrue(player.containsMessage("You need $level Agility to "))
            assertEquals(start, player.tile)
        }
    }
}

package content.area.troll_country.trollheim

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

class TrollheimRocksTest : WorldTest() {

    private data class Rocks(val id: String, val tile: Tile, val level: Int, val start: Tile, val end: Tile)

    private val rocks = listOf(
        Rocks("trollheim_rocks_easy", Tile(2870, 3671), 41, Tile(2869, 3671), Tile(2872, 3671)),
        Rocks("trollheim_rocks_easy", Tile(2871, 3671), 41, Tile(2872, 3671), Tile(2869, 3671)),
        Rocks("trollheim_rocks_medium", Tile(2878, 3666), 43, Tile(2878, 3665), Tile(2878, 3668)),
        Rocks("trollheim_rocks_medium", Tile(2878, 3667), 43, Tile(2878, 3668), Tile(2878, 3665)),
        Rocks("trollheim_rocks_hard", Tile(2908, 3682), 44, Tile(2907, 3682), Tile(2909, 3684)),
        Rocks("trollheim_rocks_hard", Tile(2909, 3683), 44, Tile(2909, 3684), Tile(2907, 3682)),
        Rocks("trollheim_rocks", Tile(2901, 3680), 47, Tile(2900, 3680), Tile(2903, 3680)),
        Rocks("trollheim_rocks", Tile(2902, 3680), 47, Tile(2903, 3680), Tile(2900, 3680)),
        Rocks("trollheim_rocks_advanced", Tile(2910, 3686), 15, Tile(2911, 3686), Tile(2909, 3686)),
        Rocks("trollheim_rocks_advanced", Tile(2910, 3686), 15, Tile(2909, 3686), Tile(2911, 3686)),
    )

    @TestFactory
    fun `Climb rocks`() = rocks.map { (id, tile, level, start, end) ->
        dynamicTest("Climb $id at $tile from $start") {
            val player = createPlayer(start)
            player.levels.set(Skill.Agility, level)

            player.objectOption(GameObjects.find(tile, id), "Climb")
            tick(12)

            assertEquals(end, player.tile)
        }
    }

    @TestFactory
    fun `Can't climb rocks without level`() = rocks.map { (id, tile, level, start) ->
        dynamicTest("Can't climb $id at $tile without level $level") {
            val player = createPlayer(start)
            player.levels.set(Skill.Agility, level - 1)

            player.objectOption(GameObjects.find(tile, id), "Climb")
            tick(5)

            assertTrue(player.containsMessage("You need an Agility level of $level"))
            assertEquals(start, player.tile)
        }
    }
}

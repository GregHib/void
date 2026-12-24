package content.area.karamja.herblore_habitat

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class HabitatVinesTest : WorldTest() {

    @TestFactory
    fun `Climb over vines both ways`() = listOf(Tile(2954, 2941), Tile(2949, 2916), Tile(2952, 2901)).map { tile ->
        dynamicTest("$tile") {
            val vine = GameObjects.find(tile, "herblore_habitat_vine")
            val north = tile.add(1, 1)
            val south = tile.add(1, -1)
            val player = createPlayer(north)

            player.objectOption(vine, "Climb")
            tick(5)
            assertEquals(south, player.tile)

            player.objectOption(vine, "Climb")
            tick(5)
            assertEquals(north, player.tile)
        }
    }
}

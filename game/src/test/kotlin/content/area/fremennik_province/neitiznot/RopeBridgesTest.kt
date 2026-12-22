package content.area.fremennik_province.neitiznot

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class RopeBridgesTest : WorldTest() {

    @TestFactory
    fun `Walk across bridges`() = listOf(
        Triple("neitiznot_rope_bridge_west_south", Tile(2317, 3823), Tile(2317, 3832)),
        Triple("neitiznot_rope_bridge_west_north", Tile(2317, 3832), Tile(2317, 3823)),
        Triple("neitiznot_rope_bridge_east_south", Tile(2343, 3820), Tile(2343, 3829)),
        Triple("neitiznot_rope_bridge_east_north", Tile(2343, 3829), Tile(2343, 3820)),
    ).map { (id, start, end) ->
        dynamicTest(id) {
            val player = createPlayer(start)
            val offset = if (end.y > start.y) 1 else -1
            player.objectOption(GameObjects.find(start.addY(offset), id), "Walk-across")
            tick(15)
            assertEquals(end, player.tile)
        }
    }

    @Test
    fun `Bridge to the northern isles is whole after The Fremennik Isles`() {
        val player = createPlayer(Tile(2378, 3839))
        val south = GameObjects.find(Tile(2378, 3840), "frisb_rope_bridge_south")

        player.objectOption(south, "Cross-bridge")
        tick(15)
        assertEquals(Tile(2378, 3839), player.tile)

        player["fremennik_isles"] = "completed"
        player.objectOption(south, "Cross-bridge")
        tick(15)
        assertEquals(Tile(2378, 3848), player.tile)

        player.objectOption(GameObjects.find(Tile(2378, 3847), "frisb_rope_bridge_north"), "Walk-across")
        tick(15)
        assertEquals(Tile(2378, 3839), player.tile)
    }
}

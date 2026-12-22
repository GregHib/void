package content.activity.treasure_trails

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

/**
 * Places which only matter to treasure trails and are easy to cut off without noticing.
 */
class ClueRoutesTest : WorldTest() {

    @TestFactory
    fun `Travel to clue locations and back`() = listOf(
        Route("Gorad's island", Tile(2501, 2989), Tile(2499, 2989), "Enter", Tile(2574, 3029), Tile(2575, 3029), "Climb-down"),
        Route("Water obelisk", Tile(2842, 9823), Tile(2842, 9824), "Climb-up", Tile(2842, 3423), Tile(2842, 3424), "Climb-down"),
        Route("Saba's cave", Tile(2858, 3577), Tile(2857, 3578), "Enter", Tile(2269, 4752), Tile(2268, 4750), "Exit"),
        Route("Doug Deeping", Tile(3370, 3427), Tile(3370, 3428), "Operate", Tile(3352, 9753), Tile(3352, 9752), "Climb-up"),
    ).map { route ->
        dynamicTest(route.name) {
            val player = createPlayer(route.outside)
            player["the_dig_site"] = "completed"

            player.objectOption(GameObjects.at(route.entrance).first { it.def.containsOption(route.enter) }, route.enter)
            tick(8)
            assertEquals(route.inside, player.tile)

            player.objectOption(GameObjects.at(route.exit).first { it.def.containsOption(route.leave) }, route.leave)
            tick(8)
            assertEquals(route.outside, player.tile)
        }
    }

    @Test
    fun `The winch needs a rope until The Dig Site is finished`() {
        val player = createPlayer(Tile(3370, 3427))
        player.objectOption(GameObjects.find(Tile(3370, 3428), "digsite_winch_north_east"), "Operate")
        tick(8)
        assertEquals(Tile(3370, 3427), player.tile)
    }

    @Test
    fun `Cross the swamp to Ullek and back`() {
        val player = createPlayer(Tile(3416, 2770))
        for ((obstacle, side) in listOf(
            Tile(3416, 2771) to Tile(3416, 2772),
            Tile(3421, 2783) to Tile(3421, 2784),
            Tile(3429, 2795) to Tile(3429, 2796),
            Tile(3418, 2797) to Tile(3418, 2798),
            Tile(3419, 2802) to Tile(3419, 2803, 1),
            Tile(3419, 2802, 1) to Tile(3419, 2801),
            Tile(3418, 2797) to Tile(3418, 2796),
            Tile(3429, 2795) to Tile(3429, 2794),
            Tile(3421, 2783) to Tile(3421, 2782),
            Tile(3413, 2776) to Tile(3412, 2776),
        )) {
            val target = GameObjects.at(obstacle).first { it.id.startsWith("ullek_") }
            player.objectOption(target, target.def.options!!.first { it != null }!!)
            tickIf(80) { player.tile != side }
            assertEquals(side, player.tile)
            tick(2)
        }
    }

    private data class Route(val name: String, val outside: Tile, val entrance: Tile, val enter: String, val inside: Tile, val exit: Tile, val leave: String)
}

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

    private data class Route(val name: String, val outside: Tile, val entrance: Tile, val enter: String, val inside: Tile, val exit: Tile, val leave: String)
}

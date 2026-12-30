package content.area.kandarin.tree_gnome_stronghold

import WorldTest
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.type.Tile

class GliderMapTest : WorldTest() {

    @TestFactory
    fun `Glider routes`() = listOf(
        Triple("captain_errdo", "kar_hewo", Tile(3285, 3212)),
        Triple("captain_errdo", "gandius", Tile(2972, 2965)),
        Triple("captain_errdo", "lemanto_andra", Tile(3325, 3429)),
        Triple("captain_dalbur", "ta_quir_priw", Tile(2465, 3500, 3)),
        Triple("captain_bleemadge", "ta_quir_priw", Tile(2465, 3500, 3)),
        Triple("captain_klemfoodle", "ta_quir_priw", Tile(2465, 3500, 3)),
        // Outposts only fly back to the Grand Tree
        Triple("captain_dalbur", "gandius", null),
        Triple("captain_dalbur", "lemanto_andra", null),
        Triple("captain_klemfoodle", "sindarpos", null),
    ).map { (captain, destination, expected) ->
        dynamicTest("Fly with $captain to $destination") {
            val player = createPlayer(emptyTile)
            player["the_grand_tree"] = "completed"
            val npc = createNPC(captain, emptyTile.addY(1))

            player.npcOption(npc, "Glider")
            tick(2)
            player.interfaceOption("glider_map", destination, "Travel")
            tick(5)

            assertEquals(expected ?: emptyTile, player.tile)
        }
    }
}

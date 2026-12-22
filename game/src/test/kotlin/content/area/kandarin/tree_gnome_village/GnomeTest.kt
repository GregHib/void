package content.area.kandarin.tree_gnome_village

import FakeRandom
import WorldTest
import dialogueContinue
import npcOption
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals

class GnomeTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("gnome,0,4", "gnome_2,1,6", "gnome_3,2,3", "gnome,3,10", "gnome_2,4,4")
    fun `Village gnomes have a random conversation`(id: String, roll: Int, lines: Int) {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = roll
        })
        val player = createPlayer(Tile(2530, 3168))
        val gnome = createNPC(id, Tile(2530, 3169))
        player.npcOption(gnome, "Talk-to")
        tick(3)
        player.dialogueContinue(lines)
        assertEquals(null, player.dialogue)
    }
}

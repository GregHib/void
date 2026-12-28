package content.skill.magic.spell

import WorldTest
import containsMessage
import interfaceOption
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeTeleportTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("modern,lumbridge_home_teleport,lumbridge_teleport", "ancient,edgeville_home_teleport,edgeville_home_teleport", "lunar,lunar_home_teleport,lunar_home_teleport")
    fun `Home teleport lands at the book's home and starts the cooldown`(book: String, spell: String, area: String) {
        val player = createPlayer()
        player.open("${book}_spellbook")

        player.interfaceOption("${book}_spellbook", spell, "Cast")
        tick(19)

        assertTrue(player.tile in Areas[area])

        val tile = player.tile
        player.interfaceOption("${book}_spellbook", spell, "Cast")
        tick(19)

        assertEquals(tile, player.tile)
        assertTrue(player.containsMessage("You have to wait"))
    }
}

package content.entity.player.modal.tab

import WorldTest
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.mode.Rest
import world.gregs.voidps.engine.entity.character.move.running

class OptionsTest : WorldTest() {

    @Test
    fun `Toggle number of mouse buttons`() {
        val player = createPlayer()

        player.interfaceOption("options", "mouse", "Toggle Number of Mouse Buttons")
        assertTrue(player["single_mouse_button", false])

        player.interfaceOption("options", "mouse", "Toggle Number of Mouse Buttons")
        assertFalse(player["single_mouse_button", false])
    }

    @Test
    fun `Toggle chat effects`() {
        val player = createPlayer()

        player.interfaceOption("options", "effects", "Toggle Chat Effects")
        assertTrue(player["chat_effects_disabled", false])

        player.interfaceOption("options", "effects", "Toggle Chat Effects")
        assertFalse(player["chat_effects_disabled", false])
    }

    @Test
    fun `Toggle run`() {
        val player = createPlayer()

        player.interfaceOption("options", "run", "Toggle Run")
        assertTrue(player.running)
        assertEquals("run", player["movement", "walk"])

        player.interfaceOption("options", "run", "Toggle Run")
        assertFalse(player.running)
        assertEquals("walk", player["movement", "walk"])
    }

    @Test
    fun `Rest from the run button`() {
        val player = createPlayer()

        player.interfaceOption("options", "run", "Rest")
        tick()

        assertTrue(player.mode is Rest)
    }
}

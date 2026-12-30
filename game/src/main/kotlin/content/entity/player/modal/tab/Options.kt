package content.entity.player.modal.tab

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasMenuOpen
import world.gregs.voidps.engine.client.ui.hasTypeOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

class Options : Script {

    init {
        playerSpawn {
            sendVariable("accept_aid")
        }

        interfaceOption("Graphics Settings", "options:graphics") {
            if (busy()) {
                message("Please close the interface you have open before setting your graphics options.")
                return@interfaceOption
            }
            clearCamera()
            open("graphics_options")
        }

        interfaceOption("Audio Settings", "options:audio") {
            if (busy()) {
                message("Please close the interface you have open before setting your audio options.")
                return@interfaceOption
            }
            open("audio_options")
        }

        interfaceOption("Toggle Accept Aid", "options:aid") {
            toggle("accept_aid", default = true)
        }

        interfaceOption("Toggle Number of Mouse Buttons", "options:mouse") {
            toggle("single_mouse_button")
        }

        interfaceOption("Toggle Chat Effects", "options:effects") {
            toggle("chat_effects_disabled")
        }
    }

    // Changing display mode reloads the chat box, which would drop any dialogue or tutorial box mid-conversation
    private fun Player.busy() = hasMenuOpen() || dialogue != null || hasTypeOpen("tutorial_box")
}

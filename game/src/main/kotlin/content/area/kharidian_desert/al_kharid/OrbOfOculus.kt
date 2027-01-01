package content.area.kharidian_desert.al_kharid

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.login.protocol.encode.closeInterface
import world.gregs.voidps.network.login.protocol.encode.openInterface

/**
 * The orb of oculus, bought from Faruq in Al Kharid. Gazing into the worn orb swaps the game
 * frame for a screen whose own scripts fly the camera; Escape sends the close which brings the
 * game frame back, as does being attacked.
 */
class OrbOfOculus : Script {

    init {
        itemOption("Gaze-into", "orb_of_oculus", "worn_equipment") {
            closeInterfaces()
            open("orb_of_oculus")
        }

        interfaceOpened("orb_of_oculus") {
            // The game frame closed and took the chat with it, the orb has slots of its own for it
            attach(this, "chat_box")
            attach(this, "filter_buttons")
            val background = InterfaceDefinitions.get("chat_background")
            client?.openInterface(background.permanent, background.parent(interfaces.resizable), background.id)
            // The orb ignores every key but F2 while its chat is showing, Escape included, so start with it hidden
            sendScript("orb_of_oculus_chat", 1)
        }

        interfaceClosed("orb_of_oculus") {
            release(this, "chat_box")
            release(this, "filter_buttons")
            clearCamera()
        }

        combatDamage {
            if (hasOpen("orb_of_oculus")) {
                open(interfaces.gameFrame)
            }
        }
    }

    private fun attach(player: Player, id: String) {
        val slot = InterfaceDefinitions.getComponent("orb_of_oculus", id) ?: return
        player.client?.openInterface(permanent = true, interfaceComponent = slot.id, id = InterfaceDefinitions.get(id).id)
    }

    private fun release(player: Player, id: String) {
        val slot = InterfaceDefinitions.getComponent("orb_of_oculus", id) ?: return
        player.client?.closeInterface(slot.id)
    }
}

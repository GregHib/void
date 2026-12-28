package world.gregs.voidps.engine.client.instruction.handle

import world.gregs.voidps.engine.client.instruction.InstructionHandler
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.instruction.InterfaceClosedInstruction

class InterfaceClosedHandler : InstructionHandler<InterfaceClosedInstruction>() {

    override fun validate(player: Player, instruction: InterfaceClosedInstruction): Boolean {
        val id = player.interfaces.get("main_screen") ?: player.interfaces.get("wide_screen") ?: player.interfaces.get("underlay")
        if (id != null) {
            player.interfaces.close(id)
            return true
        }
        // The orb's screen replaced the game frame, so has nothing beneath it to return to.
        // Other full screens leave by themselves, the client only loads the area again if told the world map has closed.
        if (player.interfaces.contains("orb_of_oculus")) {
            player.open(player.interfaces.gameFrame)
            return true
        }
        return false
    }
}

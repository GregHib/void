package content.area.misthalin.draynor_village

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.stop

class DraynorGuards : Script {

    init {
        huntPlayer("guard_ardougne", "guarding") { target ->
            if (target.hasClock("thieving")) {
                say("Hey, what do you think you are doing!")
                // Only one guard responds to each theft
                target.stop("thieving")
                interactPlayer(target, "Attack")
            }
        }

        huntPlayer("knight_of_ardougne", "guarding") { target ->
            if (target.hasClock("thieving") && target["stall_level", 0] >= 20) {
                say("Hey, what do you think you are doing!")
                // Only one guard responds to each theft
                target.stop("thieving")
                interactPlayer(target, "Attack")
            }
        }
    }
}

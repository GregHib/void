package content.area.kandarin.ardougne

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.stop

class ArdougneGuards : Script {

    init {
        huntPlayer("market_guard_draynor", "guarding") { target ->
            if (target.hasClock("thieving")) {
                say("Hey, what do you think you are doing!")
                // Only one guard responds to each theft
                target.stop("thieving")
                interactPlayer(target, "Attack")
            }
        }
    }
}

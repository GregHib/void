package content.area.fremennik_province.keldagrim

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.stop

class KeldagrimGuards : Script {

    init {
        huntPlayer("black_guard_keldagrim_market*", "guarding") { target ->
            if (target.hasClock("thieving")) {
                say("Hey, what do you think you are doing!")
                // Only one guard responds to each theft
                target.stop("thieving")
                interactPlayer(target, "Attack")
            }
        }
    }
}

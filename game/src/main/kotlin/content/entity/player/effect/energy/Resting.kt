package content.entity.player.effect.energy

import content.minigame.fist_of_guthix.fogMatch
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.mode.Rest

class Resting : Script {

    init {
        interfaceOption("Rest", id = "energy_orb:*,options:run") {
            if (get("movement", "walk") == "rest") {
                message("You are already resting.")
            } else if (fogMatch != null) {
                message("You are not here to do this.")
            } else {
                mode = Rest(this, -1)
            }
        }

        npcOperate("Listen-to") { (target) ->
            arriveDelay()
            val def = target.def(this)
            if (def["song", -1] != -1) {
                mode = Rest(this, def["song"])
            }
        }
    }
}

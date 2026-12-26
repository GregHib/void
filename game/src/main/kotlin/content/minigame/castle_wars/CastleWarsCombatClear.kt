package content.minigame.castle_wars

import content.entity.combat.attackers
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement

class CastleWarsCombatClear : Script {
    init {
        moved { from ->
            if (from.level != tile.level) {
                clearAttackers()
            }
        }

        entered("castle_wars_basement") {
            clearAttackers()
        }

        exited("castle_wars_basement") {
            clearAttackers()
        }
    }

    private fun world.gregs.voidps.engine.entity.character.player.Player.clearAttackers() {
        for (attacker in attackers.toList()) {
            val mode = attacker.mode
            if (mode is CombatMovement && mode.target == this) {
                attacker.mode = EmptyMode
            }
        }
    }
}

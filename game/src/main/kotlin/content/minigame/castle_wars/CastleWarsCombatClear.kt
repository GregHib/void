package content.minigame.castle_wars

import content.entity.combat.attackers
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.player.Player

class CastleWarsCombatClear : Script {
    init {
        moved { from ->
            if (from.level != tile.level && inCastleWars()) {
                clearCombat()
            }
        }

        entered("castle_wars_basement") {
            clearCombat()
        }

        exited("castle_wars_basement") {
            clearCombat()
        }
    }

    private fun Player.inCastleWars() = tile in Areas["castle_wars"] || tile in Areas["castle_wars_basement"]

    private fun Player.clearCombat() {
        if (mode is CombatMovement) {
            mode = EmptyMode
        }
        for (attacker in attackers.toList()) {
            val attackerMode = attacker.mode
            if (attackerMode is CombatMovement && attackerMode.target == this) {
                attacker.mode = EmptyMode
            }
        }
    }
}

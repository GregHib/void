package content.minigame.castle_wars

import content.entity.combat.attackers
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.timer.Timer

class CastleWarsCombatClear : Script {
    init {
        moved { from ->
            if ((from.level != tile.level || from.distanceTo(tile) > 2) && (inCastleWars() || from in Areas["castle_wars"] || from in Areas["castle_wars_basement"])) {
                clearCombat()
                clearNearbyWatchers()
                softTimers.start("castle_wars_watch_clear")
            }
        }

        entered("castle_wars_basement") {
            clearCombat()
            clearNearbyWatchers()
            softTimers.start("castle_wars_watch_clear")
        }

        exited("castle_wars_basement") {
            clearCombat()
            clearNearbyWatchers()
            softTimers.start("castle_wars_watch_clear")
        }

        timerStart("castle_wars_watch_clear") { 1 }

        timerTick("castle_wars_watch_clear") {
            clearNearbyIdleWatchers()
            Timer.CANCEL
        }
    }

    private fun Player.inCastleWars() = tile in Areas["castle_wars"] || tile in Areas["castle_wars_basement"]

    private fun Player.clearCombat() {
        steps.clear()
        clearWatch()
        if (mode is CombatMovement) {
            mode = EmptyMode
        }
        for (attacker in attackers.toList()) {
            val attackerMode = attacker.mode
            if (attackerMode is CombatMovement && attackerMode.target == this) {
                attacker.steps.clear()
                attacker.clearWatch()
                attacker.mode = EmptyMode
            }
        }
    }

    private fun Player.clearNearbyWatchers() {
        val castleWars = Areas["castle_wars"]
        val basement = Areas["castle_wars_basement"]
        for (player in Players.filter { (it.tile in castleWars || it.tile in basement) && it != this }) {
            if (player.watching(this)) {
                player.clearWatch()
                player.steps.clear()
                if (player.mode is CombatMovement && (player.mode as CombatMovement).target == this) {
                    player.mode = EmptyMode
                }
            }
        }
    }

    private fun Player.clearNearbyIdleWatchers() {
        for (player in Players.filter { it.tile.level == tile.level && it.tile.distanceTo(tile) <= 15 && it != this }) {
            if (!player.watching(this) && player.visuals.watch.index == -1) {
                player.clearWatch()
            }
        }
    }
}

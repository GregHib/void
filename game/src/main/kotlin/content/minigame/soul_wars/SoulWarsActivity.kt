package content.minigame.soul_wars

import content.minigame.soul_wars.SoulWars.Companion.leave
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer

/**
 * The activity bar, which empties while a player does nothing for their team and throws them out when it runs out
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWarsActivity : Script {
    init {
        timerStart("soul_wars_activity") { DRAIN_TICKS }

        timerTick("soul_wars_activity") {
            if (SoulWars.team(this) == null) {
                return@timerTick Timer.CANCEL
            }
            // "After two minutes, this bar will begin to decrease"
            if (hasClock("soul_wars_activity_grace")) {
                return@timerTick Timer.CONTINUE
            }
            val before = get("soul_wars_activity", MAX)
            val activity = dec("soul_wars_activity", DRAIN)
            if (activity <= 0) {
                message("You were removed from the game for not taking part.") // TODO proper message
                leave(deserted = true)
                tele(SoulWars.LOBBY)
                return@timerTick Timer.CANCEL
            }
            if (activity < LOW && before >= LOW) {
                message("<red>Your activity bar is almost empty, help your team or you will be removed from the game.") // TODO proper message
            }
            Timer.CONTINUE
        }

        combatAttack { (target, damage) ->
            val team = SoulWars.team(this) ?: return@combatAttack
            if (damage <= 0) {
                return@combatAttack
            }
            val enemy = when (target) {
                is Player -> SoulWars.team(target) == SoulWars.enemy(team)
                is NPC -> target == SoulWars.avatar(SoulWars.enemy(team))
                else -> false
            }
            if (enemy) {
                add(this, HIT)
            }
        }
    }

    companion object {
        private const val MAX = 1000
        private const val LOW = 250 // The bar turns red below a quarter
        private const val DRAIN_TICKS = 5
        private const val DRAIN = 16 // About half a percent a second: https://youtu.be/j2Kz9k2MaWg?t=262
        private const val HIT = 50 // Guessed

        /**
         * Fills some of [player]'s activity bar for helping their team
         */
        fun add(player: Player, amount: Int) {
            if (SoulWars.team(player) == null) {
                return
            }
            player.inc("soul_wars_activity", amount, max = MAX)
        }
    }
}

package content.minigame.soul_wars

import content.bot.isBot
import content.minigame.soul_wars.SoulWars.Companion.leave
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.Character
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
            drain()
        }

        combatAttack { (target, damage) ->
            if (damage > 0 && enemy(target)) {
                add(this, HIT)
            }
        }
    }

    private fun Player.drain(): Int {
        // Bots make up the numbers, and holding quiet ground is as useful as anything else they do
        if (SoulWars.team(this) == null || isBot) {
            return Timer.CANCEL
        }
        // "After two minutes, this bar will begin to decrease"
        if (hasClock("soul_wars_activity_grace")) {
            return Timer.CONTINUE
        }
        val before = get("soul_wars_activity", MAX)
        val activity = dec("soul_wars_activity", DRAIN)
        if (activity <= 0) {
            message("You were removed from the game for not taking part.") // TODO proper message
            leave(deserted = true, minutes = KICKED_MINUTES)
            tele(SoulWars.LOBBY)
            return Timer.CANCEL
        }
        if (activity < LOW && before >= LOW) {
            // https://youtu.be/orB2hiynjN0?t=41
            message("Warning: Your activity bar is getting low! Help out in the battle to refill it!")
        }
        return Timer.CONTINUE
    }

    private fun Player.enemy(target: Character): Boolean {
        val team = SoulWars.team(this) ?: return false
        return when (target) {
            is Player -> SoulWars.team(target) == SoulWars.enemy(team)
            // "Can be replenished when a player fights": the creatures count as well as the other team and its avatar
            is NPC -> target == SoulWars.avatar(SoulWars.enemy(team)) || target.id == "soul_wars_jelly" || target.id == "pyrefiend_soul_wars"
            else -> false
        }
    }

    companion object {
        private const val MAX = 1000
        private const val KICKED_MINUTES = 10 // "Cannot rejoin the waiting lobby for 10 minutes"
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

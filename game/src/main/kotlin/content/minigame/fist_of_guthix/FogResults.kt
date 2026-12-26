package content.minigame.fist_of_guthix

import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.queue.queue

/**
 * Tokens for Reggie's shop, the rating shown in the lobby and the scoreboards of the last fifty games on this world.
 *
 * The exact formulas for tokens and rating were never published, these are fitted to the results of 23 games recorded in 2009-2011:
 * https://youtu.be/N2v0VC0J35M https://youtu.be/suDefmvoGrI https://youtu.be/ZiG1y4tLTSY
 * https://youtu.be/R5FhT4vKgHY https://youtu.be/lMZaB1qZSgg https://youtu.be/Z62bhXCUE2Y
 */
class FogResults : Script {

    init {
        objectOperate("Look-at", "fist_of_guthix_lobby_scoreboard") {
            show()
        }
    }

    /**
     * Shares the duel arena's interface, which reads its rows from strings when it opens
     */
    private fun Player.show() {
        for (index in 0 until SCOREBOARD_SIZE) {
            this["duel_scoreboard_$index"] = games.getOrNull(index) ?: if (index == 0) NO_GAMES else ""
        }
        open("duel_scoreboard")
        interfaces.sendText("duel_scoreboard", "title", "Scoreboard")
        interfaces.sendText("duel_scoreboard", "subtitle", "Last fifty games on this world:")
    }

    companion object {
        private const val MAX_CHARGES = 5000
        private const val MAX_FORFEITS = 3
        private const val TIE_RATING = 2
        private const val FORFEIT_RATING = 20
        private const val SCOREBOARD_SIZE = 50
        private const val NO_GAMES = "No games have taken place yet."
        private val games = ArrayDeque<String>(SCOREBOARD_SIZE)

        /**
         * Both players of a tied game have lost
         */
        fun record(first: FogSide, second: FogSide, tied: Boolean = false) {
            // https://youtu.be/A6LzeOjJqVM?t=198
            games.addFirst("${if (tied) "Loser" else "Winner"}: ${describe(first.player)}, ${first.charges} charges. Loser: ${describe(second.player)}, ${second.charges}.")
            while (games.size > SCOREBOARD_SIZE) {
                games.removeLast()
            }
        }

        private fun describe(player: Player) = "${player.name} (${player.combatLevel})"

        fun give(side: FogSide, opponent: FogSide, won: Boolean) {
            val player = side.player
            val tied = !won && side.charges == opponent.charges
            val forfeits = player["fist_of_guthix_forfeiter", 0]
            var tokens = when {
                won -> winnings(player, side.charges)
                tied && side.charges == MAX_CHARGES -> 3
                else -> 1
            }
            if (forfeits > 0) {
                player["fist_of_guthix_forfeiter"] = forfeits - 1
                tokens /= 2
            }
            val levels = opponent.player.combatLevel - player.combatLevel
            val change = when {
                won -> (10 + (side.charges - opponent.charges) / 30 + levels / 5).coerceAtLeast(10)
                tied -> TIE_RATING
                else -> (3 - levels / 20).coerceIn(2, 4)
            }
            val rated = rate(player, if (won) change else -change)
            if (tokens > 0) {
                player.addOrDrop("fist_of_guthix_token", tokens)
            }
            AuditLog.event(player, if (won) "won_fist_of_guthix" else "lost_fist_of_guthix", opponent.player, side.charges, opponent.charges, tokens)
            val scores = "<black>You had ${side.charges} charges and your opponent had ${opponent.charges}."
            if (won) {
                player.message("<dark_green>Congratulations, you won! $scores")
                player.message("You have gained $rated rating and $tokens ${"token".plural(tokens)}.")
            } else {
                player.message("<red>You lost. $scores")
                val reward = if (tokens > 0) " and been awarded $tokens Fist of Guthix ${"token".plural(tokens)} for good effort" else ""
                player.message("You have lost ${-rated} rating$reward.")
            }
            // Players appear in the lobby first https://youtu.be/N2v0VC0J35M?t=370
            player.queue("fist_of_guthix_result", 2) {
                if (won) {
                    player.anim("fist_of_guthix_win")
                }
                player.gfx(if (won) "fist_of_guthix_win" else "stone_of_power_damage")
            }
        }

        fun forfeit(player: Player) {
            player["fist_of_guthix_forfeiter"] = (player["fist_of_guthix_forfeiter", 0] + 1).coerceAtMost(MAX_FORFEITS)
            rate(player, -FORFEIT_RATING)
            AuditLog.event(player, "forfeit_fist_of_guthix")
            player.message("You forfeit and lose the game.")
        }

        /**
         * @return how much the rating changed by, as it can't go below zero
         */
        private fun rate(player: Player, change: Int): Int {
            val previous = player["fist_of_guthix_rating", 0]
            val rating = (previous + change).coerceAtLeast(0)
            player["fist_of_guthix_rating"] = rating
            return rating - previous
        }

        private fun winnings(player: Player, charges: Int): Int {
            val total = Skill.all.sumOf { skill ->
                val level = player.levels.getMax(skill)
                if (skill == Skill.Constitution) level / 10 else level
            }
            return total / 1000 + (charges + 620) / 200
        }
    }
}

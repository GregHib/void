package content.minigame.great_orb_project

import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_END
import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_START
import content.minigame.great_orb_project.GreatOrbProjectGame.Companion.opponent
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class GreatOrbProjectOverlay : Script {
    init {
        interfaceOpened("rc_guild_overlay") {
            show()
        }

        interfaceRefresh("rc_guild_overlay") {
            show()
        }
    }

    companion object {
        private const val YELLOW_WINNER_MODEL = 41480
        private const val GREEN_WINNER_MODEL = 41479

        fun update(game: GreatOrbProjectGame) {
            for (player in game.players) {
                player.show()
            }
        }

        fun updateClock(game: GreatOrbProjectGame) {
            val anim = clockAnim(game) ?: return
            for (player in game.players) {
                player.interfaces.sendAnimation("rc_guild_overlay", "${player["gop_team", ""]}_clock", anim)
            }
        }

        fun updateScore(game: GreatOrbProjectGame) {
            for (player in game.players) {
                player.sendScore(game)
            }
        }

        private fun Player.show() {
            val game = GreatOrbProject.game(this) ?: return
            val team = get("gop_team", "")
            interfaces.sendVisibility("rc_guild_overlay", "green_layer", team == "green")
            interfaces.sendVisibility("rc_guild_overlay", "yellow_layer", team == "yellow")
            interfaces.sendVisibility("rc_guild_overlay", "text_layer", !game.inRound)
            interfaces.sendVisibility("rc_guild_overlay", "portal_open", game.portal != null && game.clock < ROUND_START && !game.inTemple(tile))
            if (!game.inRound) {
                interfaces.sendText("rc_guild_overlay", "text", status(game))
                interfaces.sendAnimation("rc_guild_overlay", "${team}_clock", clockAnim(game) ?: "rcguild_timer_32")
            }
            sendScore(game)
            val visited = if (game.clock < ROUND_START) game.altar else game.altar + 1
            for (index in 0 until visited) {
                val altar = game.altars[index]
                interfaces.sendModel("rc_guild_overlay", altar.rowId, altar.int("rune_model"))
                when (game.winners.getOrNull(index)) {
                    "yellow" -> interfaces.sendModel("rc_guild_overlay", "${altar.rowId}_winner", YELLOW_WINNER_MODEL)
                    "green" -> interfaces.sendModel("rc_guild_overlay", "${altar.rowId}_winner", GREEN_WINNER_MODEL)
                }
            }
        }

        private fun Player.sendScore(game: GreatOrbProjectGame) {
            val team = get("gop_team", "")
            val opponent = opponent(team)
            interfaces.sendText("rc_guild_overlay", "${team}_score", game.score(team).toString())
            interfaces.sendText("rc_guild_overlay", "${opponent}_team_score", game.score(opponent).toString())
        }

        private fun status(game: GreatOrbProjectGame) = when {
            !game.started && game.clock == 0 -> "Waiting for players to join."
            !game.started || game.clock >= ROUND_END -> "Waiting for portal to open."
            else -> "Waiting for orbs to appear."
        }

        /**
         * Counts down to the first portal opening then through each round
         */
        private fun clockAnim(game: GreatOrbProjectGame): String? {
            if (!game.started) {
                return when {
                    game.clock == 0 -> "rcguild_timer_32"
                    game.clock > 24 -> "rcguild_timer_${13 + (game.clock - 25) / 4}"
                    else -> "rcguild_timer_${(game.clock + 1) / 2}"
                }
            }
            return when (game.clock - ROUND_START) {
                0 -> "rcguild_timer_30sec_1"
                49 -> "rcguild_timer_30sec_2"
                98 -> "rcguild_timer_30sec_3"
                147 -> "rcguild_timer_30sec_4"
                196 -> "rcguild_timer_32"
                else -> null
            }
        }
    }
}

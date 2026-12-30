package content.minigame.great_orb_project

import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_END
import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_START
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer

class GreatOrbProjectOverlay : Script {
    init {
        interfaceOpened("rc_guild_overlay") {
            show()
            softTimers.start("gop_clock")
        }

        interfaceRefresh("rc_guild_overlay") {
            show()
        }

        interfaceClosed("rc_guild_overlay") {
            softTimers.stop("gop_clock")
        }

        variableSet("gop_stage") { _, _, to ->
            if (to != null) {
                show()
            }
        }

        npcVariableSet("gop_scored", "yellow_orb,green_orb") { _, _, _ ->
            updateScores()
        }

        timerStart("gop_clock") { 1 }

        timerTick("gop_clock") {
            updateClock()
        }
    }

    private fun Player.show() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        val team = get("gop_team", "")
        interfaces.sendVisibility("rc_guild_overlay", "green_layer", team == "green")
        interfaces.sendVisibility("rc_guild_overlay", "yellow_layer", team == "yellow")
        interfaces.sendVisibility("rc_guild_overlay", "text_layer", !game.inRound)
        interfaces.sendVisibility("rc_guild_overlay", "portal_open", game.portal != null && game.clock < ROUND_START && !game.inTemple(tile))
        if (!game.inRound) {
            interfaces.sendText("rc_guild_overlay", "text", status(game))
            interfaces.sendAnimation("rc_guild_overlay", "${team}_clock", clock(game) ?: "rcguild_timer_32")
        }
        sendScore(game)
        sendAltars(game)
    }

    private fun Player.sendAltars(game: GreatOrbProjectGame) {
        val visited = if (game.clock < ROUND_START) game.altar else game.altar + 1
        for (index in 0 until visited) {
            val altar = game.altars[index]
            interfaces.sendModel("rc_guild_overlay", altar.rowId, altar.int("rune_model"))
            val winner = game.winners.getOrNull(index)
            if (winner.isNullOrEmpty()) {
                continue
            }
            interfaces.sendModel("rc_guild_overlay", "${altar.rowId}_winner", Tables.int("great_orb_project_teams.$winner.winner_model"))
        }
    }

    private fun NPC.updateScores() {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        for (player in game.players) {
            player.sendScore(game)
        }
    }

    private fun Player.sendScore(game: GreatOrbProjectGame) {
        val team = get("gop_team", "")
        val opponent = game.opponent(team)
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
    private fun Player.updateClock(): Int {
        val game: GreatOrbProjectGame = get("gop_game") ?: return Timer.CANCEL
        val anim = clock(game) ?: return Timer.CONTINUE
        interfaces.sendAnimation("rc_guild_overlay", "${get("gop_team", "")}_clock", anim)
        return Timer.CONTINUE
    }

    private fun clock(game: GreatOrbProjectGame) = if (game.started) roundClock(game) else lobbyClock(game)

    private fun lobbyClock(game: GreatOrbProjectGame) = when {
        game.clock == 0 -> null
        game.clock > 24 -> "rcguild_timer_${13 + (game.clock - 25) / 4}"
        else -> "rcguild_timer_${(game.clock + 1) / 2}"
    }

    private fun roundClock(game: GreatOrbProjectGame) = when (game.clock - ROUND_START) {
        0 -> "rcguild_timer_30sec_1"
        49 -> "rcguild_timer_30sec_2"
        98 -> "rcguild_timer_30sec_3"
        147 -> "rcguild_timer_30sec_4"
        196 -> "rcguild_timer_32"
        else -> null
    }
}

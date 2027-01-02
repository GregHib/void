package content.minigame.conquest

import content.minigame.conquest.ConquestBattle.Companion.canStartConquest
import content.minigame.conquest.ConquestBattle.Companion.conquestProblem
import content.minigame.conquest.ConquestBattle.Companion.startConquest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.engine.timer.Timer
import kotlin.math.absoluteValue

/**
 * The conquest lobby below the Void Knights' Outpost shows the player's ranking. Players can be challenged
 * in the challenge chamber ([ConquestChallenge]) and are paired with each other whilst they wait in the auto-matching chamber.
 */
class ConquestLobby : Script {

    init {
        entered("conquest_lobby") {
            open("conquest_ranking_overlay")
            options.set(RANKING_SLOT, "Ranking")
        }

        exited("conquest_lobby") {
            close("conquest_ranking_overlay")
            options.remove("Ranking")
        }

        entered("conquest_challenge_chamber") {
            options.remove("Trade with")
            options.remove("Req Assist")
            options.set(CHALLENGE_SLOT, "Challenge")
        }

        exited("conquest_challenge_chamber") {
            options.remove("Challenge")
            options.set(TRADE_SLOT, "Trade with")
            options.set(ASSIST_SLOT, "Req Assist")
        }

        playerOperate("Ranking") { (target) ->
            if (tile !in Areas["conquest_lobby"]) {
                return@playerOperate
            }
            message("${target.name} has a Conquest ranking of ${target["conquest_ranking", 1000]}.")
        }

        entered("conquest_auto_matching_chamber") {
            if (!contains("conquest_battle") && conquestMatch == null) {
                softTimers.start("conquest_auto_match")
            }
        }

        exited("conquest_auto_matching_chamber") {
            softTimers.stop("conquest_auto_match")
        }

        timerStart("conquest_auto_match") {
            set("conquest_auto_match_ticks", 0)
            MATCH_TICKS
        }

        timerTick("conquest_auto_match") {
            if (autoMatch()) Timer.CANCEL else Timer.CONTINUE
        }

        timerStop("conquest_auto_match") {
            clear("conquest_auto_match_ticks")
        }
    }

    private fun Player.waiting() = softTimers.contains("conquest_auto_match") && !contains("conquest_battle") && conquestMatch == null && menu == null

    /**
     * Pairs the player with whoever is waiting with the closest ranking, or the bot once they've waited alone for long enough
     * @return whether a Conquest was started
     */
    private fun Player.autoMatch(): Boolean {
        if (contains("conquest_battle") || conquestMatch != null || tile !in Areas["conquest_auto_matching_chamber"]) {
            return true
        }
        if (!canStartConquest()) {
            return true
        }
        val ranking: Int = get("conquest_ranking", 1000)
        val opponent = Players
            .filter { it != this && it.tile in Areas["conquest_auto_matching_chamber"] && it.waiting() && it.conquestProblem() == null }
            .minByOrNull { (it["conquest_ranking", 1000] - ranking).absoluteValue }
        if (opponent == null) {
            if (inc("conquest_auto_match_ticks", MATCH_TICKS) < BOT_TICKS) {
                return false
            }
            strongQueue("conquest_start") {
                startConquest(null, AUTO_TURN_TIME)
            }
            return true
        }
        val match = ConquestMatch(this, opponent, staked = false, autoMatched = true)
        match.stage = ConquestMatch.Stage.Battle
        set("conquest_match", match)
        opponent["conquest_match"] = match
        opponent.softTimers.stop("conquest_auto_match")
        for (player in match.players) {
            player.message("Loading - please wait.")
        }
        strongQueue("conquest_start") {
            startConquest(opponent, AUTO_TURN_TIME)
        }
        return true
    }

    companion object {
        private const val CHALLENGE_SLOT = 1
        private const val TRADE_SLOT = 4
        private const val RANKING_SLOT = 5
        private const val ASSIST_SLOT = 7

        // Auto-matched Conquests always have a minute a turn
        private const val AUTO_TURN_TIME = 1
        private const val MATCH_TICKS = 5

        // Guessed: how long to wait alone before facing the bot
        private const val BOT_TICKS = 100
    }
}

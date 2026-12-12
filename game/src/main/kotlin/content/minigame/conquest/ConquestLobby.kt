package content.minigame.conquest

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.name

/**
 * The conquest lobby below the Void Knights' Outpost shows the player's ranking, players can be challenged
 * from the challenge chamber.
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
            message("${target.name}'s Conquest ranking is ${target["conquest_ranking", 1000]}.") // TODO proper message
        }

        playerOperate("Challenge") { (target) ->
            if (tile !in Areas["conquest_challenge_chamber"] || target.tile !in Areas["conquest_challenge_chamber"]) {
                return@playerOperate
            }
            message("Conquest battles between players are not available yet.") // TODO challenges
        }
    }

    companion object {
        private const val CHALLENGE_SLOT = 1
        private const val TRADE_SLOT = 4
        private const val RANKING_SLOT = 5
        private const val ASSIST_SLOT = 7
    }
}

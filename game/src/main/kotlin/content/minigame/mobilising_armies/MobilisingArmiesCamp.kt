package content.minigame.mobilising_armies

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The Mobilising Armies command centre in the Feldip Hills: the roster board and scoreboard.
 * The camp's npcs are hidden from players who haven't reached them in Junior Cadet Mal's tutorial.
 */
class MobilisingArmiesCamp : Script {

    init {
        entered("mobilising_armies_camp") {
            skipTutorial()
        }

        objectOperate("View", "mobilising_armies_roster_board") {
            open("mobilising_armies_player_scores")
        }

        interfaceOpened("mobilising_armies_player_scores") { id ->
            interfaces.sendText(id, "rank", "Rank: ${get("mobilising_armies_rank", 0).toDigitGroupString()}") // TODO proper message
            interfaces.sendText(id, "reward_credits", "Reward credits: ${get("mobilising_armies_reward_credits", 0).toDigitGroupString()}") // TODO proper message
            interfaces.sendText(id, "investment_credits", "Investment credits: ${get("mobilising_armies_investment_credits", 0).toDigitGroupString()}") // TODO proper message
        }

        objectOperate("View", "mobilising_armies_scoreboard,mobilising_armies_briefing_room_scoreboard") {
            // TODO the ten highest ranked recent players, the board shows "Nobody yet" until then
            open("mobilising_armies_scoreboard")
        }
    }

    /**
     * TODO tutorial: until Junior Cadet Mal's tutorial exists everybody counts as having finished it
     */
    private fun Player.skipTutorial() {
        if (get("mobilising_armies_tutorial", 0) == 0) {
            set("mobilising_armies_tutorial", TUTORIAL_FINISHED)
        }
    }

    companion object {
        // The highest value the camp's npcs are still shown at
        private const val TUTORIAL_FINISHED = 38
    }
}

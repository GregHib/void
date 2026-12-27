package content.minigame.mobilising_armies

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open

/**
 * The Mobilising Armies command centre in the Feldip Hills: the roster board and scoreboard.
 * The camp's npcs are hidden from players who haven't reached them in Junior Cadet Mal's tutorial, see [MobilisingArmiesTutorial].
 */
class MobilisingArmiesCamp : Script {

    init {
        objectOperate("View", "mobilising_armies_roster_board") {
            open("mobilising_armies_player_scores")
        }

        // Footage, 2009 and 2011: "Rank: 220", "Reward credits: 444,135", "Investment credits: 170,533"
        interfaceOpened("mobilising_armies_player_scores") { id ->
            interfaces.sendText(id, "rank", "Rank: ${get("mobilising_armies_rank", 0).toDigitGroupString()}")
            interfaces.sendText(id, "reward_credits", "Reward credits: ${get("mobilising_armies_reward_credits", 0).toDigitGroupString()}")
            interfaces.sendText(id, "investment_credits", "Investment credits: ${get("mobilising_armies_investment_credits", 0).toDigitGroupString()}")
        }

        objectOperate("View", "mobilising_armies_scoreboard,mobilising_armies_briefing_room_scoreboard") {
            // TODO the ten highest ranked recent players, the board shows "Nobody yet" until then
            open("mobilising_armies_scoreboard")
        }
    }
}

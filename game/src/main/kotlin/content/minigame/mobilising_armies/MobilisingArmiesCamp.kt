package content.minigame.mobilising_armies

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.open

/**
 * The Mobilising Armies command centre in the Feldip Hills: the roster board and the map table, see [MobilisingArmiesScoreboard] for the scoreboard.
 * The camp's npcs are hidden from players who haven't reached them in Junior Cadet Mal's tutorial, see [MobilisingArmiesTutorial].
 */
class MobilisingArmiesCamp : Script {

    init {
        objectOperate("View", "mobilising_armies_roster_board") {
            open("mobilising_armies_player_scores")
        }

        // TODO estimate: no source shows what View did, here the camera slides in over the map for a few seconds.
        // It cuts to under the canvas first, from outside it would slide through it.
        objectOperate("View", "mobilising_armies_map_table*") { (target) ->
            val centre = target.tile.add(1, 1)
            moveCamera(centre.addY(-3), 550)
            turnCamera(centre, 200)
            delay(1)
            moveCamera(centre.addY(-2), 750, SLIDE, SLIDE)
            turnCamera(centre, 200, SLIDE, SLIDE)
            delay(VIEW_TICKS)
            clearCamera()
        }

        // Footage, 2009 and 2011: "Rank: 220", "Reward credits: 444,135", "Investment credits: 170,533"
        interfaceOpened("mobilising_armies_player_scores") { id ->
            interfaces.sendText(id, "rank", "Rank: ${get("mobilising_armies_rank", 0).toDigitGroupString()}")
            interfaces.sendText(id, "reward_credits", "Reward credits: ${get("mobilising_armies_reward_credits", 0).toDigitGroupString()}")
            interfaces.sendText(id, "investment_credits", "Investment credits: ${get("mobilising_armies_investment_credits", 0).toDigitGroupString()}")
        }
    }

    private companion object {
        private const val SLIDE = 2
        private const val VIEW_TICKS = 7
    }
}

package content.area.misthalin.varrock.digsite

import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Teleport

class DigsiteWinch : Script {

    init {
        // TODO The Dig Site quest has the player tie a rope to this winch first
        objTeleportTakeOff("Operate", "digsite_winch_north_east") { _, _ ->
            if (!questCompleted("the_dig_site")) {
                message("The bucket descends, but does not reach the bottom.")
                return@objTeleportTakeOff Teleport.CANCEL
            }
            Teleport.CONTINUE
        }
    }
}

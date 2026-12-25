package content.area.misthalin.draynor_village.wise_old_man

import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script

class WiseOldManTelescope : Script {

    init {
        objectOperate("Observe", "telescope_wise_old_man") {
            set("eye_on_the_prize_task", true)
            // Where it points: "Wise Old Man" page of the RuneScape Wiki, January 2011
            statement("You look through the telescope. It's pointing towards the Wizards' Tower.") // TODO proper message and view
        }
    }
}

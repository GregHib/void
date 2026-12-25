package content.quest.member.observatory_quest

import content.activity.shooting_star.ShootingStarHandler
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script

class ShootingStarNoticeboard : Script {

    init {
        objectOperate("Read", "shooting_star_noticeboard_observatory") {
            set("star_seeker_task", true)
            val location = ShootingStarHandler.nextLocation
            if (location == null) {
                statement("There's nothing about shooting stars on the noticeboard at the moment.") // TODO proper message
                return@objectOperate
            }
            statement("The next shooting star is expected to land in ${location.region}.") // TODO proper message
        }
    }
}

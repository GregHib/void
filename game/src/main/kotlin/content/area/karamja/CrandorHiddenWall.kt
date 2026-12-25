package content.area.karamja

import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

class CrandorHiddenWall : Script {

    init {
        objectOperate("Open", "crandor_hidden_wall") { (target) ->
            if (!questCompleted("dragon_slayer")) {
                message("You see nothing but a wall...")
                return@objectOperate
            }
            message("You know from your boat accident there is more behind this wall...")
            set("back_cran_door_task", true)
            // The wall is on the south edge of its tile
            walkOverDelay(if (tile.y >= target.tile.y) target.tile.addY(-1) else target.tile)
        }
    }
}

package content.area.troll_country.god_wars_dungeon

import content.entity.obj.door.enterDoor
import net.pearx.kasechange.toTitleCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas

class GodwarsDoors : Script {

    init {
        objectOperate("Open", "big_door_saradomin_closed,big_door_bandos_closed,big_door_armadyl_closed,big_door_zamorak_closed,big_door_zaros_closed") { (target) ->
            val god = target.id.removePrefix("big_door_").removeSuffix("_closed")
            if (tile in Areas["${god}_chamber"]) {
                enterDoor(target)
                return@objectOperate
            }

            if (get("${god}_killcount", 0) < 40) {
                // https://youtu.be/Kq5Gg7ZFqs8?t=176 and recording 801 of https://rsprox.net/database
                message("This door is locked by the power of ${god.toTitleCase()}. You will need to kill at least 40 of his followers before the door will open.")
                return@objectOperate
            }
            dec("${god}_killcount", 40)
            // Zaros' is written differently: https://youtu.be/FfSLlmtWO3s?t=92 and https://youtu.be/XVGdP_mrFeE?t=145
            message("The door devours the ${if (god == "zaros") "life force" else "life-force"} of 40 followers of ${god.toTitleCase()} that you have slain.")
            enterDoor(target)
        }
    }
}

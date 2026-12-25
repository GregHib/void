package content.area.kandarin.seers_village

import content.achievement.Tasks
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class SinclairFlourBarrel : Script {

    init {
        objectOperate("Take From", "barrel_of_flour_sinclair_mansion") {
            if (!inventory.replace("empty_pot", "pot_of_flour")) {
                message("You need an empty pot to put the flour in.") // TODO proper message
                return@objectOperate
            }
            anim("take")
            message("You take some flour from the barrel.") // TODO proper message
            Tasks.count(this, "bunch_of_flours_task", 5)
        }
    }
}

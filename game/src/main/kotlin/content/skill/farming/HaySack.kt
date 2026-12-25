package content.skill.farming

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class HaySack : Script {

    init {
        itemOnObjectOperate("empty_sack", "hay_bale*,haystack*,varrock_hay_bales*") {
            if (inventory.replace("empty_sack", "hay_sack")) {
                anim("climb_down")
                message("You fill the sack with hay.") // TODO proper message
            }
        }
    }
}

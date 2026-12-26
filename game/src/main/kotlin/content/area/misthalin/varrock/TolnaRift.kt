package content.area.misthalin.varrock

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Entrance to the dungeon of A Soul's Bane
 */
class TolnaRift : Script {

    init {
        objectOperate("Enter", "tolna_rift_empty") {
            message("You can't just jump down there.")
        }

        itemOnObjectOperate("rope", "tolna_rift_empty") {
            if (!inventory.remove("rope")) {
                return@itemOnObjectOperate
            }
            set("tolna_rift_rope_attached", true)
            message("You tie the rope to the side of the rift.") // TODO proper message
        }

        objectOperate("Enter", "tolna_rift_rope") {
            anim("climb_down")
            delay(2)
            tele(3297, 9824)
            set("you_wouldnt_like_me_when_im_angry_task", true)
        }

        objectOperate("Climb-up", "tolna_rope") {
            anim("climb_up")
            delay(2)
            tele(3309, 3452)
        }
    }
}

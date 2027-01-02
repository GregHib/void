package content.skill.crafting

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class SandPit : Script {

    init {
        // https://runescape.wiki/w/Sandpit?oldid=3727789
        itemOnObjectOperate("bucket", "sandpit,*_sandpit,handsand_sandpit_anim") {
            // Message, animation and two ticks per bucket: https://youtu.be/HVG0h_bG8es?t=78
            while (inventory.replace("bucket", "bucket_of_sand")) {
                anim("fill_bucket")
                sound("sand_bucket")
                message("You fill the bucket with sand.", ChatType.Filter)
                pause(2)
            }
        }
    }
}

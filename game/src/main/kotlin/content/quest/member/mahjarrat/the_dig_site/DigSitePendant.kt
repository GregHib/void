package content.quest.member.mahjarrat.the_dig_site

import content.skill.magic.jewellery.jewelleryTeleport
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.chat.ChatType

class DigSitePendant : Script {

    init {
        itemOption("Rub", "dig_site_pendant_#") {
            if (delayed) {
                return@itemOption
            }
            message("You rub the pendant...", ChatType.Filter)
            if (jewelleryTeleport(this, it.inventory, it.slot, Areas["dig_site_teleport"])) {
                set("return_to_senntisten_task", true)
            }
        }
    }
}

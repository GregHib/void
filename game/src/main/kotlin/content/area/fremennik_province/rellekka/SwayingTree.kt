package content.area.fremennik_province.rellekka

import content.skill.woodcutting.Hatchet
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class SwayingTree : Script {

    init {
        // https://runescape.wiki/w/Swaying_tree?oldid=3566815
        objectOperate("Cut-branch", "swaying_tree") {
            val hatchet = Hatchet.best(this)
            if (hatchet == null) {
                message("You do not have a hatchet which you have the woodcutting level to use.")
                return@objectOperate
            }
            if (!has(Skill.Woodcutting, 40, true)) {
                return@objectOperate
            }
            if (inventory.isFull()) {
                inventoryFull()
                return@objectOperate
            }
            anim("${hatchet.id}_chop")
            delay(4)
            clearAnim()
            if (!inventory.add("branch")) {
                inventoryFull()
                return@objectOperate
            }
            exp(Skill.Woodcutting, 1.0)
            message("You cut a branch from the strangely musical tree.")
        }
    }
}

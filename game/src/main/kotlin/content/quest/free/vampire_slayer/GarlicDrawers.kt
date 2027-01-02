package content.quest.free.vampire_slayer

import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class GarlicDrawers : Script {
    init {
        objectOperate("Open", "morgan_garlic_drawers") { search() }
    }

    private suspend fun Player.search() {
        if (!inventory.add("garlic")) {
            statement("The drawer contains garlic, but you don't have room to hold it at the moment.")
            return
        }
        item("garlic", "You search the drawers and find a clove of garlic.")
    }
}

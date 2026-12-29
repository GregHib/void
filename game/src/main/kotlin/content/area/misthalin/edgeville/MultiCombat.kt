package content.area.misthalin.edgeville

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.area.wilderness.inMultiCombat
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.type.Tile

class MultiCombat : Script {

    init {
        npcSpawn {
            if (multiCombat(tile)) {
                this["in_multi_combat"] = true
            }
        }

        variableSet("in_multi_combat") { _, _, to ->
            if (to == true) {
                interfaces.sendVisibility("area_status_icon", "multi_combat", true)
            } else if (to == null) {
                interfaces.sendVisibility("area_status_icon", "multi_combat", false)
            }
        }

        entered("*") {
            val offset = instanceOffset()
            if (inDungeoneering || multiCombat(tile.minus(offset))) {
                set("in_multi_combat", true)
            }
        }

        exited("*") {
            val offset = instanceOffset()
            if (inMultiCombat && !inDungeoneering && !multiCombat(tile.minus(offset))) {
                clear("in_multi_combat")
            }
        }
    }

    private fun multiCombat(tile: Tile) = Areas.get(tile.zone).any { tile in it.area && it.tags.contains("multi_combat") }
}

package content.area.misthalin.edgeville

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.area.wilderness.inMultiCombat
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas

class MultiCombat : Script {

    init {
        npcSpawn {
            if (Areas.get(tile.zone).any { tile in it.area && it.tags.contains("multi_combat") }) {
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
            if (inDungeoneering || it.tags.contains("multi_combat")) {
                set("in_multi_combat", true)
            }
        }

        exited("*") {
            if (inMultiCombat && !inDungeoneering && it.tags.contains("multi_combat")) {
                clear("in_multi_combat")
            }
        }
    }
}

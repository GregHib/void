package content.area.misthalin.edgeville

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.area.wilderness.inMultiCombat
import content.quest.instanceOffset
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.type.Tile

class MultiCombat : Script {

    init {
        npcSpawn {
            for (def in Areas.get(tile.zone)) {
                if (def.tags.contains("multi_combat")) {
                    this["in_multi_combat"] = true
                    break
                }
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
            if (inDungeoneering || Areas.get(originalTile().zone).any { it.tags.contains("multi_combat") }) {
                set("in_multi_combat", true)
            }
        }

        exited("*") {
            if (inMultiCombat && !inDungeoneering && Areas.get(originalTile().zone).none { it.tags.contains("multi_combat") }) {
                clear("in_multi_combat")
            }
        }
    }

    /**
     * Players leaving an instance still have its offset at the point they've arrived somewhere outside of it
     */
    private fun Player.originalTile(): Tile = if (Instances.reserved(tile.region)) tile.minus(instanceOffset()) else tile
}

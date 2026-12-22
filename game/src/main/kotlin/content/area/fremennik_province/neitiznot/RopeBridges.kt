package content.area.fremennik_province.neitiznot

import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject

/**
 * The bridges between the islands, the planks don't allow walking across normally.
 */
class RopeBridges : Script {

    init {
        objectOperate("Walk-across", "neitiznot_rope_bridge_*_south") { (target) ->
            crossNorth(target)
        }

        objectOperate("Walk-across", "neitiznot_rope_bridge_*_north") { (target) ->
            crossSouth(target)
        }

        // Repaired during The Fremennik Isles
        objectOperate("Cross-bridge", "frisb_rope_bridge_south") { (target) ->
            if (questCompleted("fremennik_isles")) {
                crossNorth(target)
            } else {
                message("The bridge is broken.") // TODO proper message
            }
        }

        objectOperate("Walk-across", "frisb_rope_bridge_north") { (target) ->
            crossSouth(target)
        }
    }

    private suspend fun Player.crossNorth(bridge: GameObject) {
        walkToDelay(bridge.tile.addY(-1))
        walkOverDelay(bridge.tile.addY(8))
    }

    private suspend fun Player.crossSouth(bridge: GameObject) {
        walkToDelay(bridge.tile.addY(1))
        walkOverDelay(bridge.tile.addY(-8))
    }
}

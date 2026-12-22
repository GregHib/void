package content.area.fremennik_province.neitiznot

import world.gregs.voidps.engine.Script

/**
 * The two whole bridges north of the town, the planks don't allow walking across normally.
 */
class RopeBridges : Script {

    init {
        objectOperate("Walk-across", "neitiznot_rope_bridge_*_south") { (target) ->
            walkToDelay(target.tile.addY(-1))
            walkOverDelay(target.tile.addY(8))
        }

        objectOperate("Walk-across", "neitiznot_rope_bridge_*_north") { (target) ->
            walkToDelay(target.tile.addY(1))
            walkOverDelay(target.tile.addY(-8))
        }
    }
}

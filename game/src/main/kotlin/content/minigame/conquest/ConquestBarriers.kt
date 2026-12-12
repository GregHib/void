package content.minigame.conquest

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

/**
 * The barriers into the challenge and auto-matching chambers are walked straight through, either way.
 */
class ConquestBarriers : Script {

    init {
        // Barrier on the north edge of its tile, the chamber is to the south
        objectOperate("Pass", "conquest_challenge_barrier") { (target) ->
            pass(target, target.tile.addY(1))
        }

        // Barrier on the south edge of its tile, the chamber is to the north
        objectOperate("Pass", "conquest_auto_matching_barrier") { (target) ->
            pass(target, target.tile.addY(-1))
        }
    }

    private suspend fun Player.pass(barrier: GameObject, outside: Tile) {
        walkOverDelay(if (tile == outside) barrier.tile else outside)
    }
}

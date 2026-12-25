package content.quest.member.tree_gnome_village

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.type.Direction

class LooseRailing : Script {

    init {
        objectOperate("Squeeze-through", "tree_gnome_village_railing") { (target) ->
            // The railing is on the south edge of its tile
            val north = tile.y < target.tile.y
            val direction = if (north) Direction.NORTH else Direction.SOUTH
            walkOverDelay(if (north) target.tile.add(Direction.SOUTH) else target.tile)
            face(direction)
            delay()
            message("You squeeze through the loose railing.")
            anim("railing_squeeze")
            exactMoveDelay(if (north) target.tile else target.tile.add(Direction.SOUTH), 90, direction = direction, startDelay = 15)
        }
    }
}

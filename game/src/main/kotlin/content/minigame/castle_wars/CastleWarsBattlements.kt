package content.minigame.castle_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction

/**
 * Walls around each castle can be scaled by tying a climbing rope to their battlements,
 * the rope stays until the arena is reset at the end of the game.
 */
class CastleWarsBattlements : Script {
    init {
        itemOnObjectOperate("climbing_rope", "castle_wars_battlements_*_climbable") { (target) ->
            if (CastleWars.playingTeam(this) == null) {
                message("You can't use that here.")
                return@itemOnObjectOperate
            }
            if (!inventory.remove("climbing_rope")) {
                return@itemOnObjectOperate
            }
            val team = target.id.removePrefix("castle_wars_battlements_").removeSuffix("_climbable")
            val tile = target.tile
            val rotation = target.rotation
            target.replace("castle_wars_battlements_${team}_climbable_with_rope")
            GameObjects.add("castle_wars_battlements_rope", tile, ObjectShape.WALL_DECOR_STRAIGHT_NO_OFFSET, rotation)
            message("You tie the rope to the battlements.")
        }

        objectOperate("Climb", "castle_wars_battlements_rope") { (target) ->
            val direction = direction(target)
            val outside = target.tile
            val inside = outside.add(direction)
            // Wall tops are a level above the ground, with the castle on the far side of the wall
            val up = tile.level == 0
            anim(if (up) "climb_up" else "climb_down")
            delay(2)
            tele(if (up) inside.addLevel(1) else outside.copy(level = 0))
        }
    }

    private fun direction(obj: GameObject): Direction = when (obj.rotation) {
        0 -> Direction.WEST
        1 -> Direction.NORTH
        2 -> Direction.EAST
        else -> Direction.SOUTH
    }
}

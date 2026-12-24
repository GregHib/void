package content.area.kharidian_desert

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Direction

/**
 * The way through the swamp up to the ruins.
 * https://runescape.wiki/w/Ullek
 */
class Ullek : Script {

    init {
        objectOperate("Push through", "ullek_reeds") { (target) ->
            pushThrough(this, target)
        }

        objectOperate("Climb", "ullek_fallen_pillar") { (target) ->
            climb(this, target, Direction.NORTH, 1)
        }

        objectOperate("Climb", "ullek_fallen_pillar_top") { (target) ->
            climb(this, target, Direction.SOUTH, 0)
        }
    }

    private suspend fun pushThrough(player: Player, reeds: GameObject) {
        val direction = when {
            reeds.rotation % 2 == 0 -> if (player.tile.y < reeds.y) Direction.NORTH else Direction.SOUTH
            player.tile.x < reeds.x -> Direction.EAST
            else -> Direction.WEST
        }
        player.walkOverDelay(reeds.tile)
        player.walkOverDelay(reeds.tile.add(direction))
    }

    private suspend fun climb(player: Player, pillar: GameObject, direction: Direction, level: Int) {
        player.face(direction)
        player.anim("low_wall_climb_over")
        val end = pillar.tile.add(direction)
        player.exactMoveDelay(end, 60, direction = direction)
        player.tele(end.copy(level = level))
    }
}

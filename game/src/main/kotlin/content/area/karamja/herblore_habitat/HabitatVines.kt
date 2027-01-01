package content.area.karamja.herblore_habitat

import world.gregs.voidps.engine.Script
import world.gregs.voidps.type.Direction

/**
 * Vines along the walls between the camps, anyone can climb over them.
 * https://runescape.wiki/w/Herblore_Habitat
 */
class HabitatVines : Script {

    init {
        objectOperate("Climb", "herblore_habitat_vine") { (target) ->
            val direction = if (tile.y > target.tile.y) Direction.SOUTH else Direction.NORTH
            face(direction)
            anim("low_wall_climb_over")
            exactMoveDelay(target.tile.add(1, direction.delta.y), 60, direction = direction)
        }
    }
}

package content.skill.agility.shortcut

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class Crevices : Script {

    init {
        objectOperate("Squeeze-through", "crevice_dwarven_mine") { (target) ->
            if (!has(Skill.Agility, 42)) {
                message("You need an Agility level of 42 to squeeze through the crevice.")
                return@objectOperate
            }
            val east = tile.x < 3032
            val direction = if (east) Direction.EAST else Direction.WEST
            walkToDelay(Tile(if (east) 3028 else 3035, 9806))
            face(direction)
            anim("agility_shortcut_crack_enter")
            exactMoveDelay(target.tile, direction = direction)
            anim("agilty_shortcut_tunnel_walk")
            exactMoveDelay(target.tile.copy(x = if (east) 3034 else 3029), direction = direction)
            anim("agility_shortcut_crack_leave")
            exactMoveDelay(Tile(if (east) 3035 else 3028, 9806), direction = direction)
            message("You climb your way through the narrow crevice.")
        }
    }
}

package content.area.karamja

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.chat.obstacle
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Direction

/**
 * https://runescape.wiki/w/Cairn_Isle
 */
class CairnIsle : Script {

    init {
        objectOperate("Climb", "cairn_isle_rocks") { (target) ->
            if (!has(Skill.Agility, 15)) {
                obstacle(15)
                return@objectOperate
            }
            val west = tile.x > target.tile.x
            face(if (west) Direction.WEST else Direction.EAST)
            anim("climb_up")
            delay(2)
            tele(if (west) 2791 else 2795, target.tile.y)
        }
    }
}

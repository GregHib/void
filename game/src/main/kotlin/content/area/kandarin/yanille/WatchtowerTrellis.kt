package content.area.kandarin.yanille

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.obstacle
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * The way up the Watchtower without passing its guards, there's no climbing back down.
 * https://runescape.wiki/w/Trellis_(Watchtower)
 */
class WatchtowerTrellis : Script {

    init {
        objectOperate("Climb-up", "watchtower_trellis") {
            if (!has(Skill.Agility, 18)) {
                obstacle(18)
                return@objectOperate
            }
            face(Direction.SOUTH)
            // https://youtu.be/0Ne5zWJzHaM?t=38
            message("You climb up the wall...", ChatType.Filter)
            message("...and squeeze in through the window.", ChatType.Filter)
            anim("climb_up")
            delay(2)
            tele(Tile(2548, 3117, 1))
            exp(Skill.Agility, 31.0)
        }
    }
}

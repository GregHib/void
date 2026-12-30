package content.area.troll_country.god_wars_dungeon

import content.entity.player.dialogue.type.warning
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.chat.obstacle
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * One way route from the ledge north-east of the dungeon entrance down into the wilderness.
 * https://runescape.wiki/w/Rocky_handholds_(God_Wars_Dungeon/Wilderness)
 */
class GodwarsWildernessHandholds : Script {

    init {
        // TODO players can slip and take a little damage, the chance is unknown
        objectOperate("Climb", "godwars_wilderness_handholds_top") {
            if (!has(Skill.Agility, 60)) {
                obstacle(60)
                return@objectOperate
            }
            if (!warning("godwars_wilderness_agility_route")) {
                return@objectOperate
            }
            walkOverDelay(Tile(2943, 3768))
            // https://youtu.be/VetJd0Bwf8I?t=240
            for (tile in listOf(Tile(2947, 3767), Tile(2950, 3767))) {
                anim("human_climbing_down")
                exactMoveDelay(tile, delay = 120, direction = Direction.WEST)
            }
            clearAnim()
        }

        objectOperate("Climb", "godwars_wilderness_handholds_bottom") {
            message("The rocks are too steep to climb from this side.")
        }
    }
}

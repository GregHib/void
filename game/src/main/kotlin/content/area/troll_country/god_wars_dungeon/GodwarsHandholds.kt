package content.area.troll_country.god_wars_dungeon

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * Icy climb between the dungeon entrance and the beacon to the north-east
 * https://runescape.wiki/w/Rocky_handholds_(God_Wars_Dungeon/Wilderness)
 */
class GodwarsHandholds : Script {

    init {
        objectOperate("Climb", "godwars_handholds_bottom") {
            if (nimble()) {
                walkToDelay(Tile(2928, 3757))
                renderEmote("climbing")
                walkOverDelay(Tile(2927, 3761))
                clearRenderEmote()
            }
        }

        objectOperate("Climb", "godwars_handholds_top") {
            if (nimble()) {
                walkToDelay(Tile(2927, 3761))
                anim("human_climbing_down")
                exactMoveDelay(Tile(2928, 3757), startDelay = 10, delay = 120, direction = Direction.NORTH)
                clearAnim()
            }
        }
    }

    private fun Player.nimble(): Boolean {
        if (has(Skill.Agility, 60)) {
            return true
        }
        message("You need an Agility level of 60 to use this shortcut.") // TODO proper message
        return false
    }
}

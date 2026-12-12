package content.skill.agility.shortcut

import content.quest.questCompleted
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
 * Shortcut between Canifis and the river Salve: a railing, some rocks and another railing.
 */
class PaterdomusShortcut : Script {

    init {
        objectOperate("Squeeze-through", "paterdomus_railing_north") { (target) ->
            if (!canUseShortcut()) {
                return@objectOperate
            }
            val south = target.tile.addY(-1)
            if (tile.y >= target.tile.y) {
                squeezeThrough(target.tile, south, Direction.SOUTH)
            } else {
                squeezeThrough(south, target.tile, Direction.NORTH)
            }
        }

        objectOperate("Squeeze-through", "paterdomus_railing_west") { (target) ->
            if (!canUseShortcut()) {
                return@objectOperate
            }
            val west = target.tile.addX(-1)
            if (tile.x >= target.tile.x) {
                squeezeThrough(target.tile, west, Direction.WEST)
            } else {
                squeezeThrough(west, target.tile, Direction.EAST)
            }
        }

        objectOperate("Climb", "paterdomus_rocks_east,paterdomus_rocks_west") {
            if (!canUseShortcut()) {
                return@objectOperate
            }
            if (tile.x >= 3426) {
                walkOverDelay(Tile(3427, 3477))
                renderEmote("climbing")
                walkOverDelay(Tile(3426, 3477))
                walkOverDelay(Tile(3425, 3476))
                walkOverDelay(Tile(3424, 3476))
                clearRenderEmote()
            } else {
                walkOverDelay(Tile(3424, 3476))
                anim("human_climbing_down", delay = 10)
                exactMoveDelay(Tile(3427, 3477), delay = 120, direction = Direction.WEST)
                clearAnim()
            }
        }
    }

    private fun Player.canUseShortcut(): Boolean {
        if (!questCompleted("priest_in_peril")) {
            message("You need to have completed Priest in Peril to use this shortcut.")
            return false
        }
        if (!has(Skill.Agility, 65)) {
            message("You need an Agility level of 65 to negotiate this obstacle.")
            return false
        }
        return true
    }

    private suspend fun Player.squeezeThrough(from: Tile, to: Tile, direction: Direction) {
        walkOverDelay(from)
        anim("climb_through_pipe")
        exactMoveDelay(to, startDelay = 15, delay = 30, direction = direction)
    }
}

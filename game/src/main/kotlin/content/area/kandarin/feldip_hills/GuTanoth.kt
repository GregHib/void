package content.area.kandarin.feldip_hills

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction

/**
 * The way through the ogre city to its eastern market.
 * https://runescape.wiki/w/Watchtower_(quest)
 */
class GuTanoth : Script {

    init {
        objectOperate("Climb-over", "gu_tanoth_battlement") { (target) ->
            if (!questCompleted("watchtower")) {
                npc<Neutral>("ogre_guard_gu_tanoth_3", "Stop, creature! Only friends of ogres may pass.") // TODO proper message
                return@objectOperate
            }
            val direction = if (tile.x < target.tile.x) Direction.EAST else Direction.WEST
            face(direction)
            anim("low_wall_climb_over")
            exactMoveDelay(target.tile.add(direction).copy(y = tile.y), direction = direction)
        }

        objectOperate("Jump-over", "gu_tanoth_gap_south") { (target) ->
            if (!has(Skill.Agility, 25)) {
                npc<Neutral>("ogre_guard_gu_tanoth_4", "Come back when you've got the moves!")
                return@objectOperate
            }
            if (!inventory.remove("coins", 20)) {
                npc<Neutral>("ogre_guard_gu_tanoth_4", "You need to pay 20 coins to jump the bridge.") // TODO proper message
                return@objectOperate
            }
            message("You pay the guard 20 coins.") // TODO proper message
            jump(target, Direction.NORTH)
        }

        // Only paying on the way in is a guess, the toll is described for crossing to the market
        objectOperate("Jump-over", "gu_tanoth_gap_north") { (target) ->
            jump(target, Direction.SOUTH)
        }
    }

    private suspend fun Player.jump(gap: GameObject, direction: Direction) {
        walkToDelay(gap.tile)
        face(direction)
        delay()
        anim("low_fence_jump")
        exactMoveDelay(gap.tile.addY(direction.delta.y * 3), 60, direction = direction)
    }
}

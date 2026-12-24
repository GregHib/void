package content.area.kandarin.feldip_hills

import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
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
 * https://runescape.wiki/w/Transcript:Watchtower
 */
class GuTanoth : Script {

    init {
        objectOperate("Climb-over", "gu_tanoth_battlement") { (target) ->
            if (!questCompleted("watchtower")) {
                npc<Neutral>("ogre_guard_gu_tanoth_3", "Oi! Where do you think you are going? You are for the cooking pot!")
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
            npc<Neutral>("ogre_guard_gu_tanoth_4", "Oi! Little thing. If you want to cross here, you must pay me 20 gold pieces first!")
            player<Confused>("You want me to give you 20 gold pieces to let me jump off a bridge?")
            npc<Neutral>("ogre_guard_gu_tanoth_4", "That's what I said, like it or lump it.")
            choice {
                option<Neutral>("Okay, I'll pay it.") {
                    pay(target)
                }
                option<Neutral>("Forget it, I'm not paying.") {
                    npc<Neutral>("ogre_guard_gu_tanoth_4", "In that case you're not crossing.")
                }
            }
        }

        objectOperate("Jump-over", "gu_tanoth_gap_north") { (target) ->
            jump(target, Direction.SOUTH)
            player<Neutral>("I'm glad that was easier on the way back!")
        }
    }

    private suspend fun Player.pay(gap: GameObject) {
        npc<Neutral>("ogre_guard_gu_tanoth_4", "A wise choice, little thing.")
        if (!inventory.remove("coins", 20)) {
            npc<Neutral>("ogre_guard_gu_tanoth_4", "And where is your money? Grrrr! Do you want to get hurt or something?")
            return
        }
        jump(gap, Direction.NORTH)
        message("You daringly jump across the chasm.")
        player<Neutral>("Phew! I just made it.")
    }

    private suspend fun Player.jump(gap: GameObject, direction: Direction) {
        walkToDelay(gap.tile)
        face(direction)
        delay()
        anim("low_fence_jump")
        exactMoveDelay(gap.tile.addY(direction.delta.y * 3), 60, direction = direction)
    }
}

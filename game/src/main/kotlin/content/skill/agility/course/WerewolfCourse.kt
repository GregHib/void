package content.skill.agility.course

import content.area.morytania.haunted_woods.WerewolfGuard
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Obstacles up to the death slide, which can only be crossed in one direction.
 * https://runescape.wiki/w/Werewolf_Agility_Course?oldid=3888760
 */
class WerewolfCourse : Script {

    private val stones = listOf(Tile(3538, 9875), Tile(3538, 9877), Tile(3540, 9877), Tile(3540, 9879), Tile(3540, 9881))

    init {
        objectApproach("Jump-to", "werewolf_stepping_stone") { (target) ->
            jumpTo(target)
        }

        objectOperate("Jump", "werewolf_hurdle*") { (target) ->
            jumpOver(target)
        }

        objectOperate("Squeeze-through", "werewolf_pipe") { (target) ->
            squeezeThrough(target)
        }

        objectOperate("Climb-up", "werewolf_skull_slope") { (target) ->
            climb(target)
        }
    }

    private suspend fun Player.jumpTo(target: GameObject) {
        val index = stones.indexOf(target.tile)
        if (index == 0 && tile.y < target.tile.y) {
            // Walk over like any other object, so the player can change their mind on the way
            approachRange(2)
            if (!tile.within(target.tile, 2)) {
                return
            }
            // The first stone is the only way onto the course, so a boost running out can't leave anyone stuck on it
            if (!has(Skill.Agility, 60, message = true)) {
                return
            }
            val shore = target.tile.addY(-2)
            walkToDelay(shore)
            if (tile != shore) {
                return
            }
            arriveDelay()
            throwStick()
        } else if (index < 1 || tile != stones[index - 1]) {
            message("You can't reach that from here.")
            return
        }
        // Jumps are two ticks apart, though the next can be clicked as soon as the last lands
        delay(remaining("stepping_stone_delay"))
        start("stepping_stone_delay", 2)
        anim("human_jump_stones")
        sound("jump", delay = 5)
        exp(Skill.Agility, 10.0)
        exactMove(target.tile, startDelay = 12, delay = 34, direction = target.tile.delta(tile).toDirection())
        delay()
    }

    private fun Player.throwStick() {
        val boss = NPCs.findOrNull(tile.regionLevel, "agility_boss") ?: return
        if (inventory.contains("stick")) {
            boss.say("Why didn't you hand the stick over?!!?")
            return
        }
        boss.face(Direction.NORTH)
        boss.say("FETCH!!!!!")
        boss.anim("werewolf_throw_stick")
        boss.shoot("werewolf_stick_travel", boss.tile.addY(30), flightTime = 150)
        // TODO the full spread of tiles it can land on is unconfirmed
        val landing = Tile(random.nextInt(3538, 3544), random.nextInt(9911, 9913))
        FloorItems.add(landing, "stick", disappearTicks = 150, owner = this)
    }

    private suspend fun Player.jumpOver(target: GameObject) {
        if (tile.y > target.tile.y) {
            message("You can't jump over that from this side.") // TODO proper message
            return
        }
        val start = Tile(tile.x.coerceIn(target.tile.x, target.tile.x + target.width - 1), target.tile.y - 1)
        walkToDelay(start)
        anim("human_jump_hurdle")
        sound("hurdle")
        exp(Skill.Agility, 20.0)
        exactMove(start.addY(2), startDelay = 8, delay = 50, direction = Direction.NORTH)
        delay(2)
    }

    private suspend fun Player.squeezeThrough(target: GameObject) {
        if (tile.y > target.tile.y) {
            message("You can't squeeze through that from this side.") // TODO proper message
            return
        }
        encourage()
        // https://youtu.be/6WeTv6AFPDk?t=148
        anim("climb_through_pipe", delay = 20)
        sound("squeeze_in", delay = 7)
        exactMove(target.tile.addY(2), startDelay = 24, delay = 120, direction = Direction.NORTH)
        delay(4)
        anim("climb_through_pipe")
        sound("squeeze_in", delay = 10)
        exp(Skill.Agility, 15.0)
        exactMove(target.tile.addY(5), delay = 80, direction = Direction.NORTH)
        delay(3)
        clearAnim()
    }

    private suspend fun Player.climb(target: GameObject) {
        if (tile.x < target.tile.x) {
            message("You can't climb down that way.") // TODO proper message
            return
        }
        if (inventory.contains("stick")) {
            encourage()
        } else {
            trainerSay("You idiot - you've forgotten the stick!!!!")
        }
        renderEmote("climbing")
        sound("climbing_loop", repeat = 4, delay = 10)
        walkOverDelay(target.tile.addX(-2))
        clearRenderEmote()
        exp(Skill.Agility, 25.0)
    }

    private fun Player.encourage() {
        if (!WerewolfGuard.disguised(this)) {
            trainerSay("You shouldn't even be here, human!")
            return
        }
        trainerSay(encouragements.random(random))
    }

    private fun Player.trainerSay(text: String) {
        NPCs.at(tile.regionLevel)
            .filter { it.id == "agility_trainer" && it.tile.within(tile, 12) }
            .minByOrNull { it.tile.distanceTo(tile) }
            ?.say(text)
    }

    companion object {
        // https://oldschool.runescape.wiki/w/Transcript:Agility_Trainer
        private val encouragements = listOf(
            "Remember - a slow wolf is a hungry wolf!!",
            "Get on with it - you need your whiskers plucking!!!!",
            "Claws first - think later.",
            "Imagine the smell of blood in your nostrils!!!",
            "I never really wanted to be an agility trainer...",
            "It'll be worth it when you hunt!!",
            "Let's see those powerful backlegs at work!!",
            "Let the bloodlust take you!!",
            "You're the slowest wolf I've ever had the misfortune to witness!!",
            "When you're done there's a human with your name on it!!",
        )
    }
}

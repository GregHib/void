package content.minigame.gnomeball

import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.moveCamera
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

class GnomeballGoal : Script {

    init {
        objectApproach("Shoot", "gnome_goal") { (target) ->
            approachRange(SHOOT_RANGE)
            shootAt(target)
        }
    }

    private suspend fun Player.shootAt(goal: GameObject) {
        if (!Gnomeball.playing(this)) {
            return
        }
        if (!Gnomeball.hasBall(this)) {
            message(Gnomeball.NO_BALL)
            return
        }
        if (tile.x >= goal.tile.x) {
            message("You can't score from behind the goal.") // TODO proper message
            return
        }
        val distance = tile.distanceTo(goal.tile)
        steps.clear()
        face(goal)
        message("You throw the ball at the goal...", ChatType.Filter)
        moveCamera(CAMERA, CAMERA_HEIGHT, speed = 100, acceleration = 100)
        turnCamera(tile, LOOK_HEIGHT, speed = 100, acceleration = 100)
        delay(1)
        if (!Gnomeball.playing(this) || !Gnomeball.takeBall(this)) {
            clearCamera()
            return
        }
        anim("human_gnomeball_throw")
        val flight = 5 * distance
        shoot("gnomeball_travel", goal.tile, delay = 41, flightTime = flight, height = 41, endHeight = 41, curve = 15)
        areaSound("gnomeball_throw", tile, delay = 10)
        sound("gnomeball_score")
        // TODO unsure of the chance to score
        val ranged = levels.get(Skill.Ranged)
        val scored = random.nextInt(100) < (ranged + 40 - distance * 6).coerceIn(5, 95)
        delay(if (distance > 7) 4 else 3)
        if (scored && Gnomeball.playing(this)) {
            goal()
            delay(CELEBRATE_TICKS)
        } else {
            message("You miss the goal.") // TODO proper message
        }
        clearCamera()
    }

    private fun Player.goal() {
        val score = inc("gnomeball_score")
        message("... and score!", ChatType.Filter)
        moveCamera(CHEER_CAMERA, CAMERA_HEIGHT, speed = 10, acceleration = 20)
        turnCamera(CHEERLEADER_VIEW, LOOK_HEIGHT, speed = 10, acceleration = 20)
        jingle("gnomeball_goal")
        // TODO unsure of the experience past the fifth goal, using the per goal amounts from the wiki
        val experience = EXPERIENCE[(score - 1).coerceIn(EXPERIENCE.indices)]
        exp(Skill.Agility, experience)
        exp(Skill.Ranged, experience)
        if (score < WINNING_SCORE) {
            interfaces.sendText("gnomeball_overlay", "score", score.toString())
            cheer("GOAL")
            return
        }
        exp(Skill.Agility, WIN_EXPERIENCE)
        exp(Skill.Ranged, WIN_EXPERIENCE)
        set("gnomeball_score", 0)
        set("gnomeball_stored_ball", true)
        interfaces.sendText("gnomeball_overlay", "score", "0")
        message("You win!")
        cheer("$name Wins")
    }

    private fun cheer(text: String) {
        for (npc in NPCs.at(CHEERLEADERS.zone)) {
            if (npc.id == "cheerleader") {
                npc.say(text)
            }
        }
    }

    companion object {
        private const val SHOOT_RANGE = 12
        private const val WINNING_SCORE = 5
        private const val WIN_EXPERIENCE = 25.0
        private const val CAMERA_HEIGHT = 300
        private const val LOOK_HEIGHT = 250
        private const val CELEBRATE_TICKS = 4
        private val EXPERIENCE = doubleArrayOf(4.0, 5.0, 6.0, 7.0, 5.0)
        private val CAMERA = Tile(2407, 3488)
        private val CHEER_CAMERA = Tile(2399, 3490)
        private val CHEERLEADER_VIEW = Tile(2397, 3493)
        private val CHEERLEADERS = Tile(2396, 3495)
    }
}

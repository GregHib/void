package content.minigame.gnomeball

import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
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
            message("You don't have the ball.") // TODO proper message
            return
        }
        if (tile.x >= goal.tile.x) {
            message("You can't score from behind the goal.") // TODO proper message
            return
        }
        val distance = tile.distanceTo(goal.tile)
        if (!Gnomeball.takeBall(this)) {
            return
        }
        steps.clear()
        face(goal)
        anim("human_gnomeball_throw")
        shoot("gnomeball_travel", goal.tile, delay = 41, flightTime = 45, height = 41, endHeight = 10, curve = 15)
        areaSound("gnomeball_throw", tile, delay = 10)
        message("You throw the ball.")
        // TODO unsure of the chance to score
        val ranged = levels.get(Skill.Ranged)
        val scored = random.nextInt(100) < (ranged + 40 - distance * 6).coerceIn(5, 95)
        delay(3)
        if (!Gnomeball.playing(this)) {
            return
        }
        if (scored) {
            goal()
        } else {
            message("You miss the goal.") // TODO proper message
        }
    }

    private fun Player.goal() {
        val score = inc("gnomeball_score")
        jingle("gnomeball_goal")
        // TODO unsure of the experience, using the per goal amounts from the wiki
        val experience = EXPERIENCE[(score - 1).coerceIn(EXPERIENCE.indices)]
        exp(Skill.Agility, experience)
        exp(Skill.Ranged, experience)
        if (score < WINNING_SCORE) {
            message("You score a goal!") // TODO proper message
            interfaces.sendText("gnomeball_overlay", "score", score.toString())
            cheer("Goal!")
            return
        }
        exp(Skill.Agility, WIN_EXPERIENCE)
        exp(Skill.Ranged, WIN_EXPERIENCE)
        set("gnomeball_score", 0)
        set("gnomeball_stored_ball", true)
        interfaces.sendText("gnomeball_overlay", "score", "0")
        // TODO unsure how the prize is handed out
        message("You've won the game! The referee will give you a gnomeball when you leave.")
        cheer("You Win!")
    }

    private fun cheer(text: String) {
        for (npc in NPCs.at(CHEERLEADERS.zone)) {
            if (npc.id == "cheerleader") {
                npc.say(text)
                npc.anim("gnome_cheer")
            }
        }
    }

    companion object {
        private const val SHOOT_RANGE = 12
        private const val WINNING_SCORE = 5
        private const val WIN_EXPERIENCE = 25.0
        private val EXPERIENCE = doubleArrayOf(4.0, 5.0, 6.0, 7.0, 5.0)
        private val CHEERLEADERS = Tile(2396, 3495)
    }
}

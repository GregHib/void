package content.minigame.skullball

import content.area.morytania.haunted_woods.WerewolfGuard
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.move.canTravel
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Kick a skull through ten goals in order and then into the hole at the end, the quicker the better.
 * https://runescape.wiki/w/Werewolf_Skullball?oldid=3648087
 */
class Skullball : Script {

    init {
        npcOperate("Tap", "skullball") { (target) ->
            kick(target, 1)
        }

        npcOperate("Kick", "skullball") { (target) ->
            kick(target, 4)
        }

        npcOperate("Shoot", "skullball") { (target) ->
            kick(target, 9)
        }

        npcOperate("Show-Goal", "skullball") { (target) ->
            showGoal(target)
        }

        npcTimerStart("skullball_roll") { 1 }

        npcTimerTick("skullball_roll") {
            roll(this)
        }

        npcDespawn("skullball") {
            val player = owner ?: return@npcDespawn
            if (player.get<NPC>("skullball") == this) {
                player.clear("skullball")
                player.clearHint(HintType.NPC)
            }
        }

        exited("werewolf_agility_course") {
            stop(this)
        }

        playerDespawn {
            stop(this)
        }
    }

    private fun Player.kick(ball: NPC, distance: Int) {
        if (!owns(ball)) {
            return
        }
        val direction = ball.tile.delta(tile).toDirection()
        if (!direction.isCardinal()) {
            return
        }
        face(direction)
        anim("kick_skull_ball")
        areaSound("skullball_tap", ball.tile)
        roll(ball, direction, distance)
    }

    private fun Player.showGoal(ball: NPC) {
        if (!owns(ball)) {
            return
        }
        clearHint(HintType.NPC)
        markHint(goals()[get("skullball_goal", 0)].tile("tile"))
        queue.clear("skullball_show_goal")
        // https://runescape.wiki/w/Werewolf_Skullball?oldid=37187670
        queue("skullball_show_goal", 7) {
            clearHint(HintType.TILE)
            if (get<NPC>("skullball") == ball) {
                markHint(ball)
            }
        }
    }

    private fun Player.owns(ball: NPC): Boolean {
        if (get<NPC>("skullball") == ball) {
            return true
        }
        message("This isn't your ball!") // TODO proper message
        return false
    }

    /**
     * Moves one tile a tick. Hitting something sends the ball back the way it came for half of the distance it had left.
     * https://runescape.wiki/w/Werewolf_Skullball?oldid=37187670
     */
    private fun roll(ball: NPC): Int {
        val remaining = ball["skullball_distance", 0]
        if (remaining <= 0) {
            ball.mode = PauseMode
            return Timer.CANCEL
        }
        val direction = ball["skullball_direction", Direction.NONE]
        val next = ball.tile.add(direction)
        val goals = goals()
        val player = ball.owner
        if (player != null && player["skullball_goal", 0] == goals.lastIndex && next == goals.last().tile("tile") && direction == goals.last().dir("direction")) {
            finish(player)
            return Timer.CANCEL
        }
        // The posts either side of a skeleton's feet mean the ball can only reach them from in front or behind
        val goal = goals.dropLast(1).firstOrNull { it.tile("tile") == next }
        if (goal == null && !get<StepValidator>().canTravel(ball, direction.delta.x, direction.delta.y)) {
            areaSound("skullball_collide", ball.tile)
            ball["skullball_direction"] = direction.inverse()
            ball["skullball_distance"] = remaining / 2
            return roll(ball)
        }
        ball["skullball_distance"] = remaining - 1
        ball.walkTo(next, noCollision = true, forceWalk = true)
        if (goal != null) {
            passThrough(ball, goal, direction)
        }
        return Timer.CONTINUE
    }

    private fun passThrough(ball: NPC, goal: RowDefinition, direction: Direction) {
        val forward = goal.dir("direction") == direction
        GameObjects.findOrNull(goal.tile("tile"), "werewolf_goal")?.anim("werewolf_goal_${if (forward) "forward" else "backward"}")
        val player = ball.owner ?: return
        val index = player["skullball_goal", 0]
        if (!forward || goals()[index].rowId != goal.rowId) {
            return
        }
        if (index == 0) {
            player["skullball_start"] = GameLoop.tick
        }
        player["skullball_goal"] = index + 1
        player.sound("skullball_goal")
        val disguised = WerewolfGuard.disguised(player)
        trainerSay(goal.tile("tile"), if (disguised) comments(player).random(random) else "Humans play skullball worse than puppies!")
    }

    private fun finish(player: Player) {
        val ticks = GameLoop.tick - player["skullball_start", GameLoop.tick]
        // 750 for up to four minutes. After that 477 for 5:38: https://youtu.be/Damd9In4n7o?t=183
        val experience = (750 - (ticks - 400).coerceAtLeast(0) * 5 / 3).coerceAtLeast(0)
        val line = when {
            !WerewolfGuard.disguised(player) -> "The humans scored!"
            player.male -> "He shoots - He scores!!!!!"
            else -> "She shoots - She scores!!!!!"
        }
        trainerSay(player.tile, line)
        stop(player)
        player.jingle("werewolf_skullball_goal")
        player.message("Well done - you've finished the skullball course!!!")
        player.exp(Skill.Agility, experience.toDouble())
        val seconds = ticks * 6 / 10
        player.open("skullball_score")
        player.interfaces.sendText("skullball_score", "time", "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}")
        player.interfaces.sendText("skullball_score", "xp", experience.toString())
    }

    private fun trainerSay(tile: Tile, text: String) {
        NPCs.at(tile.regionLevel)
            .filter { it.id == "skullball_trainer" && it.tile.within(tile, 15) }
            .minByOrNull { it.tile.distanceTo(tile) }
            ?.say(text)
    }

    // https://oldschool.runescape.wiki/w/Transcript:Skullball_Trainer
    private fun comments(player: Player) = listOf(
        "You have truly gifted paws!",
        "I've never seen anything like it!",
        "You need a few more skullball lessons.",
        "Keep it up!",
        "Don't give up the day job!",
        "Look at ${if (player.male) "him" else "her"} go!",
        "Pathetic!",
        "What - a - goal !!!",
        "That was just plain lucky.",
    )

    private fun goals() = Tables.get("skullball_goals").rows()

    companion object {
        private val holes = listOf(Tile(3552, 9859), Tile(3554, 9860), Tile(3555, 9860), Tile(3557, 9859))
        private var nextHole = 0

        /**
         * Roll a new ball out of the next of the four holes, replacing the one the player already has
         */
        fun start(player: Player) {
            stop(player)
            val hole = holes[nextHole]
            nextHole = (nextHole + 1) % holes.size
            // The ball goes after eight minutes: https://runescape.wiki/w/Werewolf_Skullball?oldid=37187670
            val ball = NPCs.add("skullball", hole.addY(1), Direction.NORTH, ticks = 800, owner = player)
            ball.mode = PauseMode
            player["skullball"] = ball
            player["skullball_goal"] = 0
            player.clear("skullball_start")
            player.markHint(ball)
            roll(ball, Direction.NORTH, 3) // TODO how far it rolls out is an estimate
        }

        fun stop(player: Player) {
            val ball: NPC = player["skullball"] ?: return
            player.clear("skullball")
            player.clearHint(HintType.NPC)
            player.clearHint(HintType.TILE)
            NPCs.remove(ball)
        }

        private fun roll(ball: NPC, direction: Direction, distance: Int) {
            ball["skullball_direction"] = direction
            ball["skullball_distance"] = distance
            ball.softTimers.start("skullball_roll")
        }
    }
}

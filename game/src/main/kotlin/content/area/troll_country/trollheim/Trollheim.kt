package content.area.troll_country.trollheim

import content.entity.player.dialogue.type.warning
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.equals

class Trollheim : Script {

    init {
        objectOperate("Climb", "trollheim_rocks") { (target) ->
            if (!canClimb(47)) {
                return@objectOperate
            }
            face(target)
            if (target.tile.equals(2901, 3680)) {
                anim("human_climbing_down")
                val target = Tile(2903, 3680)
                exactMoveDelay(target, 120, direction = Direction.WEST)
                exp(Skill.Agility, 1.0)
            } else if (target.tile.equals(2902, 3680)) {
                val target = Tile(2900, 3680)
                renderEmote("climbing")
                walkOverDelay(target)
                clearRenderEmote()
                exp(Skill.Agility, 8.0)
            }
        }

        objectOperate("Climb", "trollheim_rocks_4") { (target) ->
            face(target)
            if (target.tile.equals(2885, 3684)) {
                if (tile.x >= target.tile.x) {
                    anim("rocks_climb_down")
                    exactMoveDelay(target.tile.copy(x = 2884), 50, direction = Direction.EAST)
                    exp(Skill.Agility, 1.0)
                    clearAnim()
                } else {
                    renderEmote("climbing")
                    walkOverDelay(target.tile.copy(x = 2886))
                    exp(Skill.Agility, 8.0)
                    clearRenderEmote()
                }
            } else if (target.tile.equals(2887, 3661)) {
                if (tile.y >= target.tile.y) {
                    anim("rocks_climb_down", delay = 15)
                    exactMoveDelay(target.tile.addY(-1), 50, direction = Direction.NORTH)
                    exp(Skill.Agility, 1.0)
                    clearAnim()
                } else {
                    renderEmote("climbing")
                    walkOverDelay(target.tile.addY(1))
                    exp(Skill.Agility, 1.0)
                    clearRenderEmote()
                }
            }
        }

        objectOperate("Climb", "trollheim_rocks_5") { (target) ->
            face(target)
            if (target.tile.equals(2885, 3683)) {
                if (tile.x >= target.tile.x) {
                    anim("rocks_climb_down")
                    exactMoveDelay(target.tile.addX(-1), 50, direction = Direction.EAST)
                    exp(Skill.Agility, 1.0)
                    clearAnim()
                } else {
                    renderEmote("climbing")
                    walkOverDelay(target.tile.addX(1))
                    exp(Skill.Agility, 8.0)
                    clearRenderEmote()
                }
            } else if (target.tile.equals(2888, 3661)) {
                if (tile.y >= target.tile.y) {
                    anim("rocks_climb_down", delay = 15)
                    exactMoveDelay(target.tile.addY(-1), 50, direction = Direction.NORTH)
                    exp(Skill.Agility, 1.0)
                    clearAnim()
                } else {
                    renderEmote("climbing")
                    walkOverDelay(target.tile.addY(1))
                    exp(Skill.Agility, 1.0)
                    clearRenderEmote()
                }
            }
        }

        objectOperate("Climb", "trollheim_rocks_hard") { (target) ->
            if (!canClimb(44)) {
                return@objectOperate
            }
            face(target)
            if (target.tile.equals(2908, 3682)) {
                anim("human_climbing_down", delay = 10)
                exactMoveDelay(target.tile, 40, direction = Direction.WEST)
                anim("human_climbing_down", delay = 10)
                exactMoveDelay(Tile(2909, 3684), 120, direction = Direction.SOUTH)
                exp(Skill.Agility, 8.0)
                face(Direction.SOUTH)
                clearAnim()
            } else if (target.tile.equals(2909, 3683)) {
                renderEmote("climbing")
                walkOverDelay(Tile(2909, 3682))
                clearRenderEmote()
                delay()
                renderEmote("climbing")
                walkOverDelay(Tile(2907, 3682))
                exp(Skill.Agility, 8.0)
                clearRenderEmote()
            }
        }

        objectOperate("Climb", "trollheim_rocks_advanced") { (target) ->
            if (!canClimb(15)) {
                return@objectOperate
            }
            face(target)
            message("You climb onto the rock...")
            anim("rocks_pile_climb", delay = 30)
            val direction = if (tile.x >= target.tile.x) Direction.WEST else Direction.EAST
            exactMoveDelay(target.tile.add(direction), startDelay = 30, delay = 94, direction = direction)
            message("...and step down the other side.")
            clearAnim()
        }

        objectOperate("Climb", "trollheim_rocks_medium") { (target) ->
            if (!canClimb(43)) {
                return@objectOperate
            }
            // TODO 1-4 damage on failure
            face(Direction.NORTH)
            if (tile.y >= target.tile.y) {
                anim("human_climbing_down", delay = 10)
                exactMoveDelay(target.tile.addY(-2), 120, direction = Direction.NORTH)
                clearAnim()
            } else {
                renderEmote("climbing")
                walkOverDelay(target.tile.addY(2))
                clearRenderEmote()
            }
            exp(Skill.Agility, 8.0)
        }

        objectOperate("Climb", "trollheim_rocks_wilderness") { (target) ->
            climbWildernessRocks(target)
        }

        objectOperate("Climb", "trollheim_rocks_easy") { (target) ->
            if (!canClimb(41)) {
                return@objectOperate
            }
            // TODO 1-4 damage on failure
            face(Direction.NORTH)
            if (tile.x >= target.tile.x) {
                anim("human_climbing_down", delay = 10)
                exactMoveDelay(target.tile.addX(-2), 120, direction = Direction.EAST)
                clearAnim()
            } else {
                renderEmote("climbing")
                walkOverDelay(target.tile.addX(2))
                clearRenderEmote()
            }
            exp(Skill.Agility, 8.0)
        }
    }

    // TODO failing

    private fun Player.canClimb(level: Int): Boolean {
        if (!has(Skill.Agility, level)) {
            message("You need an Agility level of $level to negotiate these rocks.")
            return false
        }
        return true
    }

    /**
     * One way route from Trollheim down into the wilderness, made of four sets of rocks.
     */
    private suspend fun Player.climbWildernessRocks(target: GameObject) {
        if (!has(Skill.Agility, 64)) {
            message("You need an Agility level of 64 to negotiate this obstacle.")
            return
        }
        when {
            target.tile.x < 2920 -> if (tile.x < 2917) {
                climbUp(listOf(Tile(2915, 3672), Tile(2918, 3672)))
            } else {
                climbDown(Tile(2918, 3672), Tile(2915, 3672), Direction.EAST)
            }
            target.tile.x < 2930 -> if (tile.x < 2923) {
                climbDown(Tile(2921, 3672), Tile(2924, 3673), Direction.WEST)
            } else {
                climbUp(listOf(Tile(2924, 3673), Tile(2923, 3673), Tile(2922, 3672), Tile(2921, 3672)))
            }
            target.tile.y < 3680 -> if (tile.x < 2948) {
                if (!warning("trollheim_wilderness_entrance")) {
                    message("You decide not to climb down into the wilderness.", ChatType.Filter)
                    return
                }
                climbDown(Tile(2946, 3678), Tile(2947, 3678), Direction.WEST, animDelay = 0)
                climbDown(Tile(2947, 3678), Tile(2950, 3681), Direction.WEST, animDelay = 0)
            }
            else -> message("This looks just too dangerous to climb.")
        }
    }

    private suspend fun Player.climbUp(path: List<Tile>) {
        walkOverDelay(path.first())
        renderEmote("climbing")
        for (step in path.drop(1)) {
            walkOverDelay(step)
        }
        clearRenderEmote()
    }

    private suspend fun Player.climbDown(from: Tile, to: Tile, direction: Direction, animDelay: Int = 10) {
        walkOverDelay(from)
        anim("human_climbing_down", delay = animDelay)
        exactMoveDelay(to, delay = 120, direction = direction)
        clearAnim()
    }
}

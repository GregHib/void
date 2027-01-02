package content.skill.agility.course

import content.entity.combat.hit.damage
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.statement
import content.entity.player.inv.item.addOrDrop
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.clearRenderEmote
import world.gregs.voidps.engine.entity.character.player.renderEmote
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Area
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import kotlin.math.abs

/**
 * The course climbs clockwise around the pyramid, falling off an obstacle lands on the level below it.
 *
 * Experience and damage: https://runescape.wiki/w/Agility_Pyramid?oldid=3998145
 * Messages and timing: https://youtu.be/iNAS2gQ5SPU?t=81
 */
class AgilityPyramid : Script {

    init {
        for (level in 1..3) {
            entered("agility_pyramid_level_$level") {
                set("agility_pyramid_level", level)
            }
            exited("agility_pyramid_level_$level") {
                set("agility_pyramid_level", 0)
            }
        }

        objectOperate("Climb", "agility_pyramid_outer_rocks,agility_pyramid_inner_rocks") { (target) ->
            if (tile.x > target.tile.x) {
                renderEmote("climbing")
                sound("climbing_loop", repeat = 4)
                walkOverDelay(tile.addX(-4))
                clearRenderEmote()
                return@objectOperate
            }
            // https://runescape.wiki/w/Agility_Pyramid?oldid=3998145#Starting_off
            if (!has(Skill.Agility, 30)) {
                message("You must be level 30 agility or higher to climb down the rocks.")
                return@objectOperate
            }
            anim("human_climbing_down")
            sound("climbing_loop", delay = 10, repeat = 4)
            exactMoveDelay(tile.addX(4), 120, Direction.WEST)
            clearAnim()
        }

        objectOperate("Climb-over", "agility_pyramid_low_wall") { (target) ->
            val direction = travel(target)
            val start = tile
            message("You climb the low wall...", ChatType.Filter)
            if (failed(69, 180)) {
                anim("low_wall_fall")
                exactMoveDelay(start.add(direction), 30, direction)
                delay(2)
                damage(40)
                exactMoveDelay(start, 30, direction)
                message("... but lose your balance!", ChatType.Filter) // TODO proper message
                return@objectOperate
            }
            anim("low_wall_climb_over")
            exactMoveDelay(ahead(start, direction, 2), 60, direction)
            message("... and make it over.", ChatType.Filter)
            reward(target, direction, 8.0)
        }

        objectOperate("Jump", "agility_pyramid_jump_gap") { (target) ->
            val direction = travel(target)
            face(direction)
            message("You jump the gap...", ChatType.Filter)
            if (failed(75, 1)) {
                anim("agility_pyramid_gap_jump_fall")
                exactMoveDelay(ahead(tile, direction, 1), 60, direction, startDelay = 25)
                message("... and miss your footing.", ChatType.Filter)
                // Hangs in the air before dropping out of sight
                delay(5)
                clearAnim()
                fall(side(target.tile), 80)
                return@objectOperate
            }
            anim("agility_pyramid_gap_jump")
            exactMoveDelay(ahead(tile, direction, 3), 60, direction, startDelay = 25)
            delay()
            reward(target, direction, 22.0)
        }

        objectOperate("Cross", "agility_pyramid_ledge*") { (target) ->
            val direction = travel(target)
            val start = start(target, direction)
            val clockwise = direction == forward(target.tile)
            walkToDelay(start)
            message("You put your foot on the ledge and try to edge across...", ChatType.Filter)
            face(direction)
            anim(if (clockwise) "ledge_stand_right" else "ledge_stand_left")
            renderEmote(if (clockwise) "ledge_balance_4" else "ledge_balance_3")
            delay()
            if (failed(64, 220)) {
                walkOverDelay(ahead(start, direction, 2))
                clearRenderEmote()
                anim(if (clockwise) "ledge_fall_right" else "ledge_fall_left")
                message("You slip and fall to the level below.", ChatType.Filter)
                fall(side(target.tile), 100)
                return@objectOperate
            }
            walkOverDelay(ahead(start, direction, 5))
            clearRenderEmote()
            anim(if (clockwise) "ledge_stand_away_right" else "ledge_stand_away_left")
            message("You skillfully edge across the gap.", ChatType.Filter)
            reward(target, direction, 52.0)
        }

        objectOperate("Cross", "agility_pyramid_gap_*") { (target) ->
            val direction = travel(target)
            val start = start(target, direction)
            val clockwise = direction == forward(target.tile)
            walkToDelay(start)
            face(direction)
            anim(if (clockwise) "agility_pyramid_handholds_on_right" else "agility_pyramid_handholds_on_left")
            renderEmote(if (clockwise) "handholds_right" else "handholds_left")
            delay()
            if (failed(64, 220)) {
                walkOverDelay(ahead(start, direction, 2))
                clearRenderEmote()
                anim(if (clockwise) "agility_pyramid_handholds_fall_right" else "agility_pyramid_handholds_fall_left")
                delay(2)
                fall(side(target.tile), 80)
                return@objectOperate
            }
            walkOverDelay(ahead(start, direction, 5))
            clearRenderEmote()
            if (clockwise) {
                anim("agility_pyramid_handholds_off")
            }
            reward(target, direction, 56.4)
        }

        objectOperate("Cross", "agility_pyramid_plank_*") { (target) ->
            val direction = travel(target)
            walkToDelay(target.tile)
            message("You walk carefully across the slippery plank...", ChatType.Filter)
            renderEmote("rope_balance")
            if (failed(69, 180)) {
                walkOverDelay(ahead(target.tile, direction, 2))
                clearRenderEmote()
                anim("agility_pyramid_plank_fall")
                delay()
                fall(side(target.tile), 100)
                return@objectOperate
            }
            walkOverDelay(ahead(target.tile, direction, 5))
            clearRenderEmote()
            reward(target, direction, 56.4)
        }

        objectOperate("Climb", "agility_pyramid_top_rocks") {
            face(Direction.EAST)
            anim("agility_pyramid_top_climb")
            delay(3)
            val taken = get("agility_pyramid_top_taken", false)
            if (!taken) {
                set("agility_pyramid_top_taken", true)
                addOrDrop("pyramid_top")
            }
            delay(3)
            if (taken) {
                message("You find nothing on top of the pyramid.")
                return@objectOperate
            }
            jingle("agility_pyramid_top")
            item("pyramid_top", "You find a golden pyramid!")
        }

        objectOperate("Enter", "agility_pyramid_doorway*") {
            tele(3364, 2830, 0)
            if (get("agility_pyramid_top_taken", false)) {
                clear("agility_pyramid_top_taken")
                exp(Skill.Agility, 300.0)
            }
            statement("You climb down the steep passage. It leads to the base of the pyramid.")
        }

        for (i in 1..5) {
            entered("agility_pyramid_rolling_block_$i") { area ->
                rollBlock("agility_pyramid_tilt_$i", area.area)
            }
        }

        npcSpawn("agility_pyramid_block,agility_pyramid_block_2") {
            mode = PauseMode
            softTimers.start("agility_pyramid_block")
        }

        npcTimerStart("agility_pyramid_block") { BLOCK_REST_TICKS }

        npcTimerTick("agility_pyramid_block") {
            if (remove<Boolean>("agility_pyramid_block_out") == true) {
                blockWalkway(false)
                exactMove(ahead(tile, side(tile).inverse(), 2), 30)
                return@npcTimerTick BLOCK_REST_TICKS
            }
            set("agility_pyramid_block_out", true)
            exactMove(ahead(tile, side(tile), 2), 30)
            areaSound("agility_pyramid_block_slide", tile, radius = 10)
            blockWalkway(true)
            pushPlayers()
            BLOCK_OUT_TICKS
        }
    }

    /**
     * Stone blocks tilt when stepped on, throwing the player across or rolling them off. Walls through the middle of
     * the blocks stop them being walked across.
     */
    private fun Player.rollBlock(tilt: String, area: Area) {
        if (queue.contains("agility_pyramid_block")) {
            return
        }
        steps.clear()
        val block = tile
        val forward = forward(block)
        // The wall stops the far half being reached unless coming from the other side
        val backwards = ahead(block, forward, 1) !in area
        strongQueue("agility_pyramid_block") {
            // Stops anywhere clicked since stepping on being walked to while falling
            mode = EmptyMode
            set(tilt, true)
            areaSound("agility_pyramid_block_tilt", block)
            // https://oldschool.runescape.wiki/w/Agility_Pyramid#Obstacles
            if (backwards || failed(69, 180)) {
                anim("agility_pyramid_tilt_fall")
                delay()
                fall(side(block), if (backwards) 10 else 60)
                delay()
            } else {
                anim("trap_jump")
                exactMoveDelay(ahead(block, forward, 2), 60, forward)
                exp(Skill.Agility, 12.0)
            }
            clear(tilt)
        }
    }

    /**
     * Stops players walking into a block which is already out, they wait for it to move
     */
    private fun NPC.blockWalkway(block: Boolean) {
        for (tile in tile.toCuboid(2, 2)) {
            if (block) {
                Collisions.add(tile.x, tile.y, tile.level, CollisionFlag.OBJECT)
            } else {
                Collisions.remove(tile.x, tile.y, tile.level, CollisionFlag.OBJECT)
            }
        }
    }

    private fun NPC.pushPlayers() {
        val side = side(tile)
        val walkway = tile.toCuboid(2, 2)
        for (space in walkway) {
            for (player in Players.at(space)) {
                if (player.delayed || player.dead || player.queue.contains("agility_pyramid_block")) {
                    continue
                }
                player.steps.clear()
                // Pushed off the edge then drops, having looked down
                val edge = ahead(space, side, 1) !in walkway
                player.strongQueue("agility_pyramid_block") {
                    if (tile != space) {
                        return@strongQueue
                    }
                    anim(if (edge) "agility_pyramid_block_push_edge" else "agility_pyramid_block_push")
                    exactMoveDelay(ahead(tile, side, if (edge) 1 else 2), if (edge) 30 else 60, side)
                    delay(if (edge) 2 else 1)
                    clearAnim()
                    tele(below(tile))
                    damage(80)
                }
            }
        }
    }

    /**
     * Fall off the [side] of the pyramid to the level below
     */
    private suspend fun Player.fall(side: Direction, damage: Int) {
        val landing = below(ahead(tile, side, 2))
        // The summit is too far away on the map to move from directly
        tele(below(tile))
        exactMove(landing, 15, side.inverse())
        delay()
        damage(damage)
    }

    private fun below(tile: Tile): Tile = if (tile.level == 2 && tile in Areas["agility_pyramid_summit"]) {
        tile.add(320, -1856, 1)
    } else {
        tile.addLevel(-1)
    }

    /**
     * Whether an obstacle is failed, never at [level] or above with a [chance] out of 256 of success at level 1.
     * TODO exact rates, fitted so a climb averages 9 falls at level 50, 3 at 60 and only jump gaps are failed at 69
     *  https://oldschool.runescape.wiki/w/Agility_Pyramid#Introduction
     */
    private fun Player.failed(level: Int, chance: Int): Boolean = !Settings["agility.disableCourseFailure", false] && !Level.success(levels.get(Skill.Agility), level, chance)

    /**
     * TODO whether going back over an obstacle gives experience is unknown
     */
    private fun Player.reward(target: GameObject, direction: Direction, experience: Double) {
        if (direction == forward(target.tile)) {
            exp(Skill.Agility, experience)
        }
    }

    /**
     * The side of the pyramid [tile] is on
     */
    private fun side(tile: Tile): Direction {
        // Doubled as the centre is between tiles
        val summit = tile in Areas["agility_pyramid_summit"]
        val x = tile.x * 2 - if (summit) 6089 else 6729
        val y = tile.y * 2 - if (summit) 9395 else 5683
        return when {
            abs(x) > abs(y) -> if (x < 0) Direction.WEST else Direction.EAST
            y < 0 -> Direction.SOUTH
            else -> Direction.NORTH
        }
    }

    private fun forward(tile: Tile): Direction = side(tile).rotate(2)

    /**
     * Direction across [target] from the end the player is at
     */
    private fun Player.travel(target: GameObject): Direction {
        val forward = forward(target.tile)
        val distance = (target.tile.x - tile.x) * forward.delta.x + (target.tile.y - tile.y) * forward.delta.y
        // Some ends are stood on
        val back = if (distance == 0) target.id.contains("_end") else distance < 0
        return if (back) forward.inverse() else forward
    }

    /**
     * Tile before the end of a ledge or gap, on the lane against the pyramid
     */
    private fun start(target: GameObject, direction: Direction): Tile {
        if (target.width == 1) {
            return target.tile
        }
        val inner = side(target.tile).inverse()
        // Two by two, so step out from the corner closest to the pyramid and the player
        val corner = target.tile.add(
            if (inner == Direction.EAST || direction == Direction.WEST) 1 else 0,
            if (inner == Direction.NORTH || direction == Direction.SOUTH) 1 else 0,
        )
        return ahead(corner, direction.inverse(), 1)
    }

    private fun ahead(tile: Tile, direction: Direction, distance: Int): Tile = tile.add(direction.delta.x * distance, direction.delta.y * distance)

    companion object {
        // https://youtu.be/iNAS2gQ5SPU?t=161
        private const val BLOCK_OUT_TICKS = 2

        // TODO unknown, at least the 5 ticks seen at https://youtu.be/iNAS2gQ5SPU?t=163
        private const val BLOCK_REST_TICKS = 9
    }
}

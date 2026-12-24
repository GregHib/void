package content.area.misthalin.zanaris.puro_puro

import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * The wheat of the Puro-Puro maze; pushing through it and the sections which periodically grow and wilt.
 * Timings are taken from OSRS packet recordings.
 * Elnock manages the wheat.
 */
class PuroPuroMaze : Script {

    private class Wall(val tile: Tile, val vertical: Boolean, val gate: Boolean) {
        var closed = false
        var changing = false

        /**
         * Scenery removed from the end tiles while closed, to be restored on wilting
         */
        val originals = mutableListOf<GameObject>()

        fun tile(index: Int): Tile = if (vertical) tile.addY(index) else tile.addX(index)

        val rotation: Int
            get() = if (vertical) 2 else 1

        fun endRotation(index: Int): Int = when {
            vertical -> if (index == 0) 2 else 0
            else -> if (index == 0) 3 else 1
        }
    }

    private val walls = mutableListOf<Wall>()
    private var step = 0

    init {
        npcSpawn("elnock_inquisitor") {
            resetWalls()
            softTimers.start("puro_puro_walls")
        }

        npcTimerStart("puro_puro_walls") {
            step = 0
            STEPS[step]
        }

        // Every 15 ticks two sections grow and two wilt
        npcTimerTick("puro_puro_walls") {
            if (step % 2 == 0) {
                grow()
            } else {
                wilt()
            }
            step = (step + 1) % STEPS.size
            STEPS[step]
        }

        objectOperate("Push-through", "ii_maze_wheat_*") { (target) ->
            push(target.tile)
        }
    }

    private val hardWork = Triple(10, "puro_puro_push_slow", "You push through the wheat. It's hard work, though.")

    private suspend fun Player.push(wheat: Tile) {
        val delta = wheat.delta(tile)
        if (abs(delta.x) + abs(delta.y) != 1) {
            return
        }
        val destination = wheat.add(delta)
        if (Collisions.check(destination.x, destination.y, destination.level, BLOCKED)) {
            message("You can't push through the wheat there.") // TODO proper message
            return
        }
        // TODO the odds of each speed aren't documented
        val strength = levels.get(Skill.Strength)
        val affinity = get("farmers_affinity", 0) > 0
        val failed = affinity && random.nextInt(10) == 0 // TODO how often the bonus fails isn't documented
        var (ticks, anim, text) = when {
            failed -> hardWork
            Level.success(strength, 20..150) -> Triple(6, "puro_puro_push_fast", "You use your strength to push through the wheat in the most efficient fashion.")
            Level.success(strength, 60..220) -> Triple(8, "puro_puro_push", "You use your strength to push through the wheat.")
            else -> hardWork
        }
        val slow = ticks == hardWork.first
        if (affinity && !failed) {
            ticks -= 3
        }
        val direction = Direction.of(destination.x - tile.x, destination.y - tile.y)
        face(direction)
        message(text, ChatType.Filter)
        // Turn to face the wheat before pushing into it
        delay(1)
        // Stop moving when the animation does, otherwise the player slides
        val moveTicks = minOf(ticks - 1, anim(anim))
        exactMoveDelay(destination, delay = moveTicks * 30, direction = direction)
        clearAnim()
        if (!slow && get("puro_puro_strength_xp", false)) {
            exp(Skill.Strength, 4.0) // TODO amount isn't documented
        }
    }

    private fun resetWalls() {
        walls.clear()
        if (!World.members) {
            return
        }
        for (row in Tables.get("puro_puro_walls").rows()) {
            val wall = Wall(row.tile("tile"), row.bool("vertical"), row.bool("gate"))
            walls.add(wall)
            if (random.nextInt(2) == 0) {
                close(wall)
            } else {
                for (i in 1..2) {
                    set(wall.tile(i), "ii_wheat_ground", wall.rotation)
                }
            }
        }
    }

    private fun NPC.grow() {
        val wall = walls.filter { !it.closed && !it.changing }.randomOrNull(random) ?: return
        wall.changing = true
        animate(wall, "ii_maze_wheat_noblock_grow_anim", "ii_wheat_grow", GROW_TICKS) {
            close(wall)
        }
    }

    private fun NPC.wilt() {
        val wall = walls.filter { it.closed && !it.changing }.randomOrNull(random) ?: return
        wall.changing = true
        wall.closed = false
        for (index in listOf(0, 3)) {
            val tile = wall.tile(index)
            if (wall.gate) {
                set(tile, "ii_maze_wheat_block1", wall.endRotation(index))
            } else {
                GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)?.let { GameObjects.remove(it) }
            }
        }
        for (obj in wall.originals) {
            GameObjects.add(obj)
        }
        wall.originals.clear()
        animate(wall, "ii_maze_wheat_noblock_wilt_anim", "ii_wheat_wilt", WILT_TICKS) {
            for (i in 1..2) {
                set(wall.tile(i), "ii_wheat_ground", wall.rotation)
            }
        }
    }

    /**
     * The client can't animate an object in the same tick it's placed, so [anim] is sent a tick later
     */
    private fun NPC.animate(wall: Wall, id: String, anim: String, ticks: Int, finished: () -> Unit) {
        val objects = (1..2).map { set(wall.tile(it), id, wall.rotation) }
        // A delay of one would run within this tick
        queue("puro_puro_anim_${wall.tile.id}", 2) {
            for (obj in objects) {
                obj.anim(anim)
            }
        }
        queue("puro_puro_finish_${wall.tile.id}", ticks + 2) {
            finished()
            wall.changing = false
        }
    }

    private fun close(wall: Wall) {
        wall.closed = true
        for (index in listOf(0, 3)) {
            val tile = wall.tile(index)
            if (wall.gate) {
                set(tile, "ii_maze_wheat_surround_gate", wall.endRotation(index))
                continue
            }
            // The centre ring has an extra push-through object on top of its wheat
            val scenery = GameObjects.getLayer(tile, ObjectLayer.GROUND)
            if (scenery != null) {
                wall.originals.add(scenery)
                GameObjects.remove(scenery)
            }
            val original = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)
            if (original != null) {
                wall.originals.add(original)
                GameObjects.remove(original)
            }
            set(tile, "ii_maze_wheat_surround_block", wall.endRotation(index))
        }
        for (i in 1..2) {
            set(wall.tile(i), "ii_maze_wheat_block_moveable1", wall.rotation)
        }
    }

    private fun set(tile: Tile, id: String, rotation: Int): GameObject {
        val current = GameObjects.getLayer(tile, ObjectLayer.GROUND_DECORATION)
            ?: return GameObjects.add(id, tile, ObjectShape.GROUND_DECOR, rotation)
        return current.replace(id, rotation = rotation)
    }

    companion object {
        private const val GROW_TICKS = 4
        private const val WILT_TICKS = 11
        private val STEPS = intArrayOf(1, 4, 6, 4)
        private const val BLOCKED = CollisionFlag.FLOOR or CollisionFlag.FLOOR_DECORATION or CollisionFlag.OBJECT
    }
}

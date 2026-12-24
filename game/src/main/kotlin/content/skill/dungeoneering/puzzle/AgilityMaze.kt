package content.skill.dungeoneering.puzzle

import content.entity.player.dialogue.type.statement
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.dungeonRoom
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.engine.queue.strongQueue
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * Pass through a corridor of traps to open the shortcut doors from the other side
 */
class AgilityMaze : Script {

    init {
        objectOperate("Open", "challenge_room_door") { (target) ->
            val room = dungeonRoom ?: return@objectOperate
            if (!opens(room, target, tile)) {
                statement("The door can't be opened from this side.")
                return@objectOperate
            }
            target.replace("challenge_room_door_opened", rotation = (target.rotation + 1) and 0x3)
        }

        // TODO unknown what the grooves do when failing
        objectOperate("Step-onto", "obs_course_bars_*") { (target) ->
            walkOverDelay(target.tile)
        }

        moved { from ->
            val room = dungeonRoom ?: return@moved
            if (room.puzzle != "agility_maze" || contains("agility_maze_trap")) {
                return@moved
            }
            val dungeon = dungeonMap ?: return@moved
            val direction = tile.delta(from).toDirection()
            val trap = room.objects(dungeon, "obs_course_blades", "obs_course_pendulum", "obs_course_wall_saw")
                .firstOrNull { covers(it, tile) && !covers(it, from) } ?: return@moved
            set("agility_maze_trap", true)
            strongQueue("agility_maze_trap") {
                pass(trap, direction)
                clear("agility_maze_trap")
            }
        }
    }

    /**
     * Doors can only be opened from the side which isn't connected to the entrance
     * TODO only the layout with a door to the south has been recorded
     */
    private fun opens(room: DungeonRoom, door: GameObject, tile: Tile): Boolean {
        val outside = (door.rotation + room.rotation) and 0x3 == 0
        return (tile == door.tile) != outside
    }

    private suspend fun Player.pass(trap: GameObject, direction: Direction) {
        if (trap.id.startsWith("obs_course_blades")) {
            blades(trap, direction)
            return
        }
        val next = tile.add(direction)
        if (!direction.isCardinal() || !blocked(direction) || !covers(trap, next)) {
            return
        }
        // TODO chance of failing
        val target = next.add(direction)
        if (trap.id.startsWith("obs_course_wall_saw")) {
            anim("dive_player", delay = 10)
            exactMove(target, delay = 49, direction = direction)
            delay(1)
            trap.anim("spinning_blades_dive")
        } else {
            anim("low_fence_jump")
            exactMove(target, delay = 60, direction = direction, startDelay = 30)
        }
        delay(1)
    }

    /**
     * The blades only cover part of the corridor
     */
    private suspend fun Player.blades(trap: GameObject, direction: Direction) {
        // TODO unknown how often the blades miss
        if (Level.success(levels.get(Skill.Agility), 64..192)) {
            return
        }
        val centre = trap.tile.add(1, 1)
        val sides = Direction.cardinal
            .filter { it != direction && !blocked(it) }
            .sortedByDescending { tile.add(it).distanceTo(centre) + if (covers(trap, tile.add(it))) 0 else 1 }
        val side = sides.firstOrNull() ?: return
        anim("puzzle_thrown_back")
        exactMove(tile.add(side), delay = 10, direction = side.inverse())
        puzzleDamage(12..14)
        delay(1)
    }

    private fun covers(trap: GameObject, tile: Tile) = tile.x in trap.x until trap.x + trap.width && tile.y in trap.y until trap.y + trap.height
}

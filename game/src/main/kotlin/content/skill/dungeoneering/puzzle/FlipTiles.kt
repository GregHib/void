package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.random

/**
 * Every tile has to be flipped to be the same colour
 */
class FlipTiles : Script {

    init {
        objectOperate("Imbue", "lights_out_tile_#_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            if (room.solved) {
                return@objectOperate
            }
            anim("summoning_special_cast")
            for (tile in room.objects(dungeon, "lights_out_tile_")) {
                if (tile.tile.distanceTo(target.tile) <= 1 && (tile.tile.x == target.tile.x || tile.tile.y == target.tile.y)) {
                    flip(tile)
                }
            }
            check(dungeon, room)
        }

        objectOperate("Force", "lights_out_tile_#_*") { (target) ->
            val dungeon = dungeonMap ?: return@objectOperate
            val room = dungeon.room(target.tile) ?: return@objectOperate
            if (room.solved) {
                return@objectOperate
            }
            message("You force the tile without changing adjacent tiles, and the released energy harms you.")
            anim("puzzle_shock")
            puzzleDamage(2..4)
            flip(target)
            check(dungeon, room)
        }
    }

    private fun flip(tile: GameObject) {
        if (tile.id.startsWith("lights_out_tile_1")) {
            tile.replace(tile.id.replace("tile_1", "tile_2")).anim("lights_out_tile_to_yellow")
        } else {
            tile.replace(tile.id.replace("tile_2", "tile_1")).anim("lights_out_tile_to_green")
        }
    }

    private fun check(dungeon: DungeonMap, room: DungeonRoom) {
        if (room.objects(dungeon, "lights_out_tile_").distinctBy { it.id }.size == 1) {
            room.solve(dungeon, "You hear a click as the last tile flips. All the doors in the room are now unlocked.")
        }
    }

    companion object {
        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val spawners = room.objects(dungeon, "lights_out_tile_spawner").shuffled(random)
            // Always start with a mix of colours
            val green = random.nextInt(1, spawners.size)
            for ((index, spawner) in spawners.withIndex()) {
                spawner.replace("lights_out_tile_${if (index < green) 1 else 2}_${dungeon.theme}")
            }
        }
    }
}

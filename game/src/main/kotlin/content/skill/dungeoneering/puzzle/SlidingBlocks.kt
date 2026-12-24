package content.skill.dungeoneering.puzzle

import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import content.skill.dungeoneering.puzzleDamage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Eight tiles in a three by three grid which can only be moved into the empty space
 */
class SlidingBlocks : Script {

    init {
        npcOperate("Move", "rand_sliding_block_puzzle_tile_*") { (target) ->
            val dungeon = dungeonMap ?: return@npcOperate
            val room = dungeon.room(target.tile) ?: return@npcOperate
            if (room.solved) {
                return@npcOperate
            }
            val tiles = room.npcs(dungeon, "rand_sliding_block_puzzle_tile_")
            val empty = (0 until 9).map { tile(dungeon, room, it) }.first { tile -> tiles.none { it.tile == tile } }
            if (!adjacent(target.tile, empty)) {
                message("You strain your powers of telekinesis, but the tile just doesn't want to go there.")
                anim("puzzle_shock")
                puzzleDamage(2..4)
                return@npcOperate
            }
            target.tele(empty)
            // Tiles are numbered in columns from the bottom left, with the top right left empty
            if (tiles.all { it.tile == tile(dungeon, room, it.id.substringAfter("tile_0").substringBefore("_").toInt() - 1) }) {
                room.solve(dungeon, "You hear a click, as a nearby door unlocks.")
            }
        }
    }

    companion object {
        /**
         * The pattern on the tiles always faces the same way regardless of the rooms rotation
         */
        private fun tile(dungeon: DungeonMap, room: DungeonRoom, index: Int) = dungeon.tile(room).add(5 + index / 3 * 2, 5 + index % 3 * 2)

        private fun adjacent(tile: Tile, empty: Tile) = tile.distanceTo(empty) == 2 && (tile.x == empty.x || tile.y == empty.y)

        fun spawn(dungeon: DungeonMap, room: DungeonRoom) {
            val positions = (0 until 9).map { tile(dungeon, room, it) }.toMutableList()
            val solved = positions.toList()
            // Shuffling with valid moves guarantees it can be solved
            while (positions == solved) {
                repeat(100) {
                    val index = (0 until 8).filter { adjacent(positions[it], positions[8]) }.random(random)
                    val empty = positions[8]
                    positions[8] = positions[index]
                    positions[index] = empty
                }
            }
            for (index in 0 until 8) {
                NPCs.add("rand_sliding_block_puzzle_tile_0${index + 1}_${dungeon.theme}", positions[index])
            }
        }
    }
}

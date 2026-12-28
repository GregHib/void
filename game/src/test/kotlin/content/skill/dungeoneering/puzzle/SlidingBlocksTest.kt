package content.skill.dungeoneering.puzzle

import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import kotlin.math.abs

class SlidingBlocksTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3])
    fun `Slide every tile into place`(rotation: Int) {
        openRoom("sliding_block", "ns", rotation = rotation, seed = rotation)
        val tiles = room.npcs(dungeon, "rand_sliding_block_puzzle_tile_").associateBy { it.id.substringAfter("tile_0").take(1).toInt() }
        val origin = dungeon.tile(room)
        val start = CharArray(9) { '9' }
        for ((number, tile) in tiles) {
            val delta = tile.tile.delta(origin)
            start[(delta.x - 5) / 2 * 3 + (delta.y - 5) / 2] = number.digitToChar()
        }
        for (number in solve(start.concatToString())) {
            assertFalse(room.solved)
            player.npcOption(tiles.getValue(number), "Move")
            tick(5)
        }

        assertTrue(room.solved)
        assertMessage("You hear a click, as a nearby door unlocks.")
    }

    @Test
    fun `Tiles not next to the empty space can't be moved`() {
        openRoom("sliding_block", "ns")
        val tiles = room.npcs(dungeon, "rand_sliding_block_puzzle_tile_")
        val health = player.levels.get(Skill.Constitution)
        val positions = tiles.associate { it.id to it.tile }
        val origin = dungeon.tile(room)
        val empty = (0 until 9).map { origin.add(5 + it / 3 * 2, 5 + it % 3 * 2) }.first { tile -> tiles.none { it.tile == tile } }
        val tile = tiles.first { it.tile.x != empty.x && it.tile.y != empty.y }

        player.npcOption(tile, "Move")
        tick(5)

        assertEquals(positions, tiles.associate { it.id to it.tile })
        assertTrue(player.levels.get(Skill.Constitution) < health)
    }

    /**
     * Tiles to move in order to reach the solved state
     */
    private fun solve(start: String): List<Int> {
        val goal = "123456789"
        val previous = mutableMapOf<String, Pair<String, Int>?>(start to null)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val state = queue.removeFirst()
            if (state == goal) {
                break
            }
            val empty = state.indexOf('9')
            for (index in 0 until 9) {
                if (abs(index / 3 - empty / 3) + abs(index % 3 - empty % 3) != 1) {
                    continue
                }
                val chars = state.toCharArray()
                chars[empty] = state[index]
                chars[index] = '9'
                val next = chars.concatToString()
                if (next !in previous) {
                    previous[next] = state to state[index].digitToInt()
                    queue.add(next)
                }
            }
        }
        val moves = mutableListOf<Int>()
        var state = goal
        while (true) {
            val (from, tile) = previous.getValue(state) ?: break
            moves.add(tile)
            state = from
        }
        return moves.reversed()
    }
}

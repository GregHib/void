package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Direction

class FlipTilesTest : DungeonPuzzleTest() {

    @Test
    fun `Imbue flips adjacent tiles`() {
        openRoom("flip_tiles", "ns")
        val tiles = room.objects(dungeon, "lights_out_tile_")
        val centre = tiles.first { tile -> tiles.count { it.tile.distanceTo(tile.tile) == 1 } == 8 }
        val before = tiles.associate { it.tile to it.id }

        use(centre, "Imbue")

        val flipped = room.objects(dungeon, "lights_out_tile_").filter { before[it.tile] != it.id }.map { it.tile }.toSet()
        assertEquals(Direction.cardinal.map { centre.tile.add(it) }.toSet() + centre.tile, flipped)
    }

    @Test
    fun `Force tiles to the same colour`() {
        openRoom("flip_tiles", "ns")
        val health = player.levels.get(Skill.Constitution)
        while (true) {
            val tile = room.objects(dungeon, "lights_out_tile_1").firstOrNull() ?: break
            assertFalse(room.solved)
            use(tile, "Force", 10)
        }

        assertTrue(room.solved)
        assertTrue(player.levels.get(Skill.Constitution) < health)
        assertMessage("You hear a click as the last tile flips.")
    }
}

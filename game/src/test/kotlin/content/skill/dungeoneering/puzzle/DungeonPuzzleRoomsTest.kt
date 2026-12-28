package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.map.instance.Instances

class DungeonPuzzleRoomsTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @ValueSource(strings = ["frozen", "abandoned", "furnished", "occult", "warped"])
    fun `Every puzzle can be opened in every layout`(theme: String) {
        val rows = Tables.get("${theme}_c5_puzzle").rows().filter { Rows.getOrNull("dungeon_puzzles.${it.string("type")}") != null }
        assertTrue(rows.isNotEmpty())
        for ((index, batch) in rows.chunked(16).withIndex()) {
            openRooms(theme, batch, rotation = index % 4, seed = index)
            tick(2)
            for (room in dungeon.grid.filterNotNull()) {
                val puzzle = room.puzzle
                assertFalse(room.solved) { "${room.name} $puzzle" }
                val exits = room.adjacentRooms.count { it != null && it != room.parent }
                val door = Tables.stringOrNull("dungeon_puzzles.$puzzle.door") ?: continue
                assertEquals(exits, room.objects(dungeon, "${door}_$theme").size) { "${room.name} $puzzle" }
            }
            Players.clear()
            NPCs.clear()
            Instances.reset()
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["frozen", "abandoned", "furnished", "occult", "warped"])
    fun `Every combination of exits has a puzzle`(theme: String) {
        val rows = Tables.get("${theme}_c5_puzzle").rows()
        val implemented = rows.filter { Rows.getOrNull("dungeon_puzzles.${it.string("type")}") != null }
        assertEquals(rows.map { it.boolList("doors") }.toSet(), implemented.map { it.boolList("doors") }.toSet())
    }

    @Test
    fun `Doors open once the puzzle is solved`() {
        openRoom("monolith", "ns")
        val exit = room.adjacentRooms[1]!!
        exit.zone = room.zone
        val door = obj("monolith_door")

        use(door, "Enter")
        assertMessage("This door is locked. It won't open until the monolith has been fully charged.")
        assertFalse(exit.open)

        room.solve(dungeon)
        use(door, "Enter")
        assertTrue(exit.open)
    }

    @Test
    fun `Puzzles are recorded in every theme`() {
        val types = Tables.get("frozen_c5_puzzle").rows().map { it.string("type") }.toSet()
        for (row in Tables.get("dungeon_puzzles").rows()) {
            assertTrue(row.rowId in types) { row.rowId }
        }
    }
}

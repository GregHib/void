package content.skill.dungeoneering

import WorldTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile

class DungeonNPCsTest : WorldTest() {

    @TestFactory
    fun `Bosses spawn in rotated rooms`() = (0..3).map { rotation ->
        DynamicTest.dynamicTest("rotation $rotation") {
            NPCs.clear()
            val room = DungeonRoom(Tile(0, 0), isCritical = true)
            room.type = DungeonRoomType.Boss
            room.name = "shadow_forger_ihlakhizan"
            room.rotation = rotation
            val dungeon = DungeonMap(1, 1, Tile(0, 0), arrayOf(room), "abandoned", 1)
            dungeon.region = Region(12850)
            dungeon.players.add(createPlayer(name = "party$rotation").index)

            DungeonNPCs.spawn(dungeon, room, 30, 6)
            NPCs.run()

            // Size 4 in the centre of a 16x16 room is in the same spot whichever way the room faces
            val boss = NPCs.first { it.id.startsWith("rand_shadow_forger_") }
            assertEquals(dungeon.tile(room).add(6, 6), boss.tile)
            assertEquals(1, room.monsters)
            for (x in 0 until 16) {
                for (y in 0 until 16) {
                    assertEquals(dungeon.tile(room, x, y), boss.dungeonRoomTile(x, y))
                }
            }
        }
    }

    @Test
    fun `Every member of the skeletal trio spawns`() {
        val room = DungeonRoom(Tile(0, 0), isCritical = true)
        room.type = DungeonRoomType.Boss
        room.name = "skeletal_trio"
        val dungeon = DungeonMap(1, 1, Tile(0, 0), arrayOf(room), "occult", 1)
        dungeon.region = Region(12850)
        dungeon.players.add(createPlayer().index)

        DungeonNPCs.spawn(dungeon, room, 36, 6)
        NPCs.run()

        assertEquals(3, room.monsters)
        for (style in listOf("melee", "range", "magic")) {
            assertTrue(NPCs.any { it.id.startsWith("rand_trio_$style") })
        }
    }
}

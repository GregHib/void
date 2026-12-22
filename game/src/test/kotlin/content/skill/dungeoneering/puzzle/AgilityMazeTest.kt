package content.skill.dungeoneering.puzzle

import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import walk
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.map.instance.Instances
import world.gregs.voidps.type.Direction

class AgilityMazeTest : DungeonPuzzleTest() {

    @Test
    fun `Dive past saw`() {
        openRoom("agility_maze", "nes")
        player.tele(tile(6, 7))
        player.walk(tile(6, 8))
        tick(4)

        assertEquals(tile(6, 10), player.tile)
    }

    @Test
    fun `Jump over pendulum`() {
        openRoom("agility_maze", "nes", rotation = 1)
        player.tele(tile(6, 10))
        player.walk(tile(7, 10))
        tick(4)

        assertEquals(tile(9, 10), player.tile)
    }

    @ParameterizedTest
    @ValueSource(strings = ["sw", "es", "ns", "nsw", "esw", "nesw", "nes"])
    fun `Shortcut doors only open from the end of the maze`(exits: String) {
        for (rotation in 0 until 4) {
            openRoom("agility_maze", exits, rotation = rotation)
            val start = area(tile(8, 2))
            val doors = room.objects(dungeon, "challenge_room_door")
            assertTrue(doors.isNotEmpty())
            for (door in doors) {
                val direction = Direction.westClockwise[door.rotation]
                val opened = listOf(door.tile, door.tile.add(direction)).sortedByDescending { it in start }.firstOrNull { tile ->
                    player.tele(tile)
                    tick()
                    player.objectOption(door, "Open")
                    tick(2)
                    player.tile == tile && room.objects(dungeon, "challenge_room_door_opened").any { it.tile == door.tile }
                }
                assertNotNull(opened) { "$exits $rotation $door" }
                assertFalse(opened in start) { "$exits $rotation $door" }
            }
            Players.clear()
            NPCs.clear()
            Instances.reset()
        }
    }

    @Test
    fun `Shortcut door only opens from one side`() {
        openRoom("agility_maze", "nes")
        val door = obj("challenge_room_door")
        player.tele(tile(2, 2))
        use(door, "Open")
        assertTrue(room.objects(dungeon, "challenge_room_door_opened").isEmpty())

        player.tele(tile(2, 3))
        use(door, "Open")
        assertTrue(room.objects(dungeon, "challenge_room_door_opened").isNotEmpty())
    }
}

package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class LeversTest : DungeonPuzzleTest() {

    @Test
    fun `Pull every lever before they reset`() {
        openRoom("levers", "ns")
        val levers = room.objects(dungeon, "synch_switch_switch")
        for ((index, lever) in levers.withIndex()) {
            assertFalse(room.solved)
            player.tele(nextTo(lever))
            use(lever, "Pull", 3)
            assertEquals(levers.size - index - 1, room.objects(dungeon, "synch_switch_switch").size)
        }

        assertTrue(room.solved)
        assertMessage("As the last lever is pulled")
    }

    @Test
    fun `Levers reset when too slow`() {
        openRoom("levers", "ns")
        val levers = room.objects(dungeon, "synch_switch_switch")
        val health = player.levels.get(Skill.Constitution)
        player.tele(nextTo(levers.first()))
        use(levers.first(), "Pull", 3)

        tick(30)

        assertFalse(room.solved)
        assertEquals(levers.size, room.objects(dungeon, "synch_switch_switch").size)
        assertTrue(player.levels.get(Skill.Constitution) < health)
        assertMessage("all the switches toggle back off")
    }
}

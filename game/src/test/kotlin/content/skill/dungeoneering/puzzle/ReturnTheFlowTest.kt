package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class ReturnTheFlowTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @CsvSource("sw,0", "nsw,1", "es,2", "ns,3", "esw,0", "nesw,1", "nes,2")
    fun `Repair pillars and clear rubble to restore the flow`(exits: String, rotation: Int) {
        openRoom("return_the_flow", exits, rotation = rotation)
        assertEquals(3, room.objects(dungeon, "restore_flow_pillar_damaged").size)

        while (true) {
            val rubble = room.objects(dungeon, "restore_flow_channel_rubble").firstOrNull { !it.id.contains("cleared") } ?: break
            assertFalse(room.solved)
            use(rubble, "Mine", 20)
        }
        while (true) {
            val pillar = room.objects(dungeon, "restore_flow_pillar_damaged").firstOrNull() ?: break
            assertFalse(room.solved)
            use(pillar, "Fix", 20)
        }

        assertTrue(room.solved)
        assertTrue(room.objects(dungeon, "restore_flow_pedestal_flowing").isNotEmpty())
        assertTrue(room.objects(dungeon, "restore_flow_channel_").none { it.id.contains("blocked") })
        assertMessage("The fountain splutters to life")
    }
}

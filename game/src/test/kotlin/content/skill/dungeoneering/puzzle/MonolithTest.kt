package content.skill.dungeoneering.puzzle

import content.entity.effect.transform
import npcOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MonolithTest : DungeonPuzzleTest() {

    @Test
    fun `Charge the monolith`() {
        openRoom("monolith", "ns")
        val monolith = npc("rand_inactive_monolith")
        player.npcOption(monolith, "Activate")
        tick(10)
        assertMessage("The monolith begins generating energy.")
        assertTrue(room.npcs(dungeon, "rand_mysterious_shade_").isNotEmpty())

        for (i in 0 until 60) {
            if (room.solved) {
                break
            }
            for (shade in room.npcs(dungeon, "rand_mysterious_shade_")) {
                shade.softTimers.stop("mysterious_shade_drain")
            }
            tick()
        }
        tick(3)

        assertTrue(room.solved)
        assertTrue(room.npcs(dungeon, "rand_mysterious_shade_").isEmpty())
        assertMessage("As the monolith reaches full charge")
    }

    @Test
    fun `Shades drain an undefended monolith`() {
        openRoom("monolith", "ns")
        val monolith = npc("rand_inactive_monolith")
        player.npcOption(monolith, "Activate")
        tick(4)
        monolith["monolith_charge"] = 3
        tickIf { monolith.transform.isNotBlank() }

        assertFalse(room.solved)
        assertTrue(room.npcs(dungeon, "rand_mysterious_shade_").none { !it.hide && !it.contains("despawning") } || room.monsters == 0)
    }
}

package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class SuspiciousGroovesTest : DungeonPuzzleTest() {

    @Test
    fun `Investigate finds one safe tile per row`() {
        openRoom("suspicious_grooves", "ns")
        assertEquals(12, (1..12).count { room.objects(dungeon, "suspicious_grooves_${it.toString().padStart(2, '0')}_").isNotEmpty() })
        for (row in 0 until 3) {
            val index = (row * 4 + (room.state shr (row * 2) and 0x3) + 1).toString().padStart(2, '0')
            val safe = obj("suspicious_grooves_${index}_")
            player.tele(nextTo(safe))
            use(safe, "Investigate")
            assertMessage("There's definitely no trap here.")
            assertTrue(room.objects(dungeon, "suspicious_grooves_${index}_").isEmpty())
            val tile = obj("suspicious_grooves_investigated_${index}_")
            use(tile, "Step-onto")
            assertEquals(tile.tile, player.tile)
        }
    }

    @Test
    fun `Stepping on a trap hurts`() {
        openRoom("suspicious_grooves", "ns")
        val safe = room.state and 0x3
        val trap = obj("suspicious_grooves_0${(safe + 1) % 4 + 1}_")
        val health = player.levels.get(Skill.Constitution)
        val start = nextTo(trap)
        player.tele(start)

        use(trap, "Step-onto", 12)

        assertMessage("The trap gets you.")
        // Thrown over the tile rather than back
        assertEquals(trap.tile.add(trap.tile.delta(start)), player.tile)
        assertTrue(player.levels.get(Skill.Constitution) < health)
    }
}

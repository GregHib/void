package content.skill.dungeoneering.puzzle

import content.entity.combat.hit.damage
import content.entity.combat.hit.hit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GhostsTest : DungeonPuzzleTest() {

    @Test
    fun `Strong ghost passes on its strength when hurt`() {
        openRoom("ghosts", "s", monsters = true)
        val ghosts = room.npcs(dungeon, "rand_runt_")
        assertEquals(2, ghosts.size)
        val strong = ghosts.single { it.transformId.startsWith("rand_runt_strong_") }
        val weak = ghosts.single { it.transformId.startsWith("rand_runt_weak_") }

        player.hit(strong, offensiveType = "melee", damage = 1)
        tick(5)

        assertTrue(strong.transformId.startsWith("rand_runt_weak_"))
        assertTrue(weak.transformId.startsWith("rand_runt_strong_"))
    }
}

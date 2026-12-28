package content.skill.dungeoneering.puzzle

import content.entity.combat.hit.damage
import content.entity.combat.hit.hit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MercenaryLeaderTest : DungeonPuzzleTest() {

    @Test
    fun `Leader calls for reinforcements when attacked`() {
        openRoom("mercenary_leader", "s", monsters = true)
        val leader = npc("rand_kill_leader_leader_")
        val monsters = room.monsters
        tick(10)
        assertEquals(monsters, room.monsters)

        player.hit(leader, offensiveType = "melee", damage = 1)
        tick(12)

        assertTrue(room.monsters > monsters)
    }
}

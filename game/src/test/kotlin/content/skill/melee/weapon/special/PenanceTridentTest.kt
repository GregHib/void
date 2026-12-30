package content.skill.melee.weapon.special

import WorldTest
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class PenanceTridentTest : WorldTest() {

    @Test
    fun `Reap kills targets with more life points than are absorbed`() {
        val player = createPlayer(emptyTile)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Magic)) {
            player.experience.set(skill, 14_000_000.0)
            player.levels.set(skill, 99)
        }
        player.equipment.set(EquipSlot.Weapon.index, "penance_trident")
        player["special_attack_energy"] = 1000
        player["special_attack"] = true
        // Always takes the chance to reap
        setRandom(object : Random() {
            override fun nextBits(bitCount: Int) = 0
        })
        val giant = createNPC("hill_giant", emptyTile.addY(4))
        assertTrue(giant.levels.get(Skill.Constitution) > 200)
        player.npcOption(giant, "Attack")
        tickIf(12) { !giant.dead }
        assertTrue(giant.dead)
        assertEquals(500, player["special_attack_energy", 0])
    }
}

package content.skill.ranged.weapon

import FakeRandom
import WorldTest
import content.entity.player.combat.special.MAX_SPECIAL_ATTACK
import content.entity.player.combat.special.specialAttackEnergy
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom

class HandCannonTest : WorldTest() {

    @BeforeEach
    fun setup() {
        setRandom(object : FakeRandom() {
            // High enough that the cannon never explodes
            override fun nextDouble() = 0.99
        })
    }

    @Test
    fun `Special attack drains half of the special energy`() {
        val player = attackWithHandCannon(special = true)

        assertEquals(MAX_SPECIAL_ATTACK / 2, player.specialAttackEnergy)
    }

    @Test
    fun `Normal attack doesn't drain special energy`() {
        val player = attackWithHandCannon(special = false)

        assertEquals(MAX_SPECIAL_ATTACK, player.specialAttackEnergy)
    }

    @Test
    fun `Normal attack uses up one shot`() {
        val player = attackWithHandCannon(special = false)

        assertEquals(99, player.equipment[EquipSlot.Ammo.index].amount)
    }

    @Test
    fun `Special attack uses up two shots`() {
        val player = attackWithHandCannon(special = true)

        assertEquals(98, player.equipment[EquipSlot.Ammo.index].amount)
    }

    @Test
    fun `Special attack needs two shots`() {
        val player = attackWithHandCannon(special = true, shots = 1)

        assertEquals(1, player.equipment[EquipSlot.Ammo.index].amount)
        assertEquals(MAX_SPECIAL_ATTACK, player.specialAttackEnergy)
    }

    private fun attackWithHandCannon(special: Boolean, shots: Int = 100): Player {
        val player = createPlayer(emptyTile)
        val npc = createNPC("giant_rat", emptyTile.addY(4))
        npc.huntMode = ""
        player.experience.set(Skill.Ranged, Level.experience(99))
        player.levels.set(Skill.Ranged, 99)
        player.equipment.set(EquipSlot.Weapon.index, "hand_cannon")
        player.equipment.set(EquipSlot.Ammo.index, "hand_cannon_shot", shots)

        if (special) {
            player.interfaceOption("combat_styles", "special_attack_bar", "Use")
        }
        player.npcOption(npc, "Attack")
        tick(4)
        return player
    }
}

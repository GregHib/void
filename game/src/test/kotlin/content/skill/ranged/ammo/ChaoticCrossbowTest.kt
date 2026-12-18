package content.skill.ranged.ammo

import FakeRandom
import WorldTest
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom

class ChaoticCrossbowTest : WorldTest() {

    @BeforeEach
    fun setup() {
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int) = 100
        })
    }

    @ParameterizedTest
    @ValueSource(strings = ["bronze_bolts", "onyx_bolts_e", "broad_tipped_bolts", "bone_bolts", "barbed_bolts", "kebbit_bolts", "long_kebbit_bolts"])
    fun `Fire any kind of bolt from a chaotic crossbow`(bolts: String) {
        val player = createPlayer(emptyTile)
        val npc = createNPC("giant_rat", emptyTile.addY(4))
        npc.huntMode = ""
        for (skill in listOf(Skill.Ranged, Skill.Slayer)) {
            player.experience.set(skill, Level.experience(99))
            player.levels.set(skill, 99)
        }
        player.equipment.set(EquipSlot.Weapon.index, "chaotic_crossbow", 1000)
        player.equipment.set(EquipSlot.Ammo.index, bolts, 100)

        player.interfaceOption("combat_styles", "style3", "Select")
        player.npcOption(npc, "Attack")
        tick(10)

        assertTrue(player.equipment[EquipSlot.Ammo.index].amount < 100)
    }
}

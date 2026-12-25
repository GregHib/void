package content.skill.ranged.weapon

import FakeRandom
import WorldTest
import content.entity.combat.hit.hit
import content.skill.prayer.getActivePrayerVarKey
import npcOption
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SalamanderTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("0, Strength", "1, Ranged", "2, Magic")
    fun `Attack with a salamander using tar`(index: Int, skill: Skill) {
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int) = until - 1
        })
        val player = createPlayer(emptyTile)
        for (combat in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)) {
            player.levels.set(combat, 99)
        }
        player.equipment.set(EquipSlot.Weapon.index, "green_salamander")
        player.equipment.set(EquipSlot.Ammo.index, "guam_tar", 100)
        player["attack_type"] = listOf("scorch", "flare", "blaze")[index]
        player["attack_style"] = listOf("aggressive", "accurate", "defensive")[index]
        player["combat_style"] = listOf("slash", "ranged", "magic")[index]
        val npc = createNPC("rat", emptyTile.addY(1))
        val before = player.experience.get(skill)

        player.npcOption(npc, "Attack")
        tick(5)

        assertTrue(player.equipped(EquipSlot.Ammo).amount < 100)
        assertTrue(player.experience.get(skill) > before)
    }

    @ParameterizedTest
    @ValueSource(strings = ["protect_from_magic", "deflect_magic"])
    fun `Magic protection prayers reduce blaze damage`(prayer: String) {
        val player = createPlayer(emptyTile)
        val target = createPlayer(emptyTile.addY(1))
        target.levels.set(Skill.Constitution, 990)
        target.addVarbit(target.getActivePrayerVarKey(), prayer)

        val damage = player.hit(target, Item("green_salamander"), "blaze", damage = 100)

        assertEquals(60, damage)
    }
}

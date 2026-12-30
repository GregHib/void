package content.entity.player.combat.special

import WorldTest
import containsMessage
import content.entity.combat.inCombat
import equipItem
import interfaceOption
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

internal class SpecialAttacksTest : WorldTest() {

    @Test
    fun `Removing a weapon turns off the special attack`() {
        val player = playerWithSpecial("dragon_dagger")

        player.itemOption("Remove", "dragon_dagger", "worn_equipment", "weapon_slot", inventory = "worn_equipment")

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertAttacksNormally(player)
    }

    @Test
    fun `Switching to a weapon without a special turns off the special attack`() {
        val player = playerWithSpecial("dragon_dagger")
        player.inventory.add("rune_scimitar")

        player.equipItem("rune_scimitar")

        assertEquals("rune_scimitar", player.equipped(EquipSlot.Weapon).id)
        assertAttacksNormally(player)
    }

    @Test
    fun `Switching to another special weapon turns off the special attack`() {
        val player = playerWithSpecial("dragon_dagger")
        player.inventory.add("dragon_longsword")

        player.equipItem("dragon_longsword")

        assertEquals("dragon_longsword", player.equipped(EquipSlot.Weapon).id)
        assertAttacksNormally(player)
    }

    @Test
    fun `Replacing a two handed weapon with a shield turns off the special attack`() {
        val player = playerWithSpecial("dragon_2h_sword")
        player.inventory.add("bronze_sq_shield")

        player.equipItem("bronze_sq_shield")

        assertTrue(player.equipped(EquipSlot.Weapon).isEmpty())
        assertAttacksNormally(player)
    }

    @Test
    fun `Changing armour keeps the special attack on`() {
        val player = playerWithSpecial("dragon_dagger")
        player.inventory.add("bronze_sq_shield")

        player.equipItem("bronze_sq_shield")

        assertEquals("bronze_sq_shield", player.equipped(EquipSlot.Shield).id)
        assertTrue(player.specialAttack)
    }

    @Test
    fun `Using up thrown weapons keeps the special attack on`() {
        val player = playerWithSpecial("rune_throwing_axe", amount = 10)

        player.equipment.remove("rune_throwing_axe", 1)

        assertEquals(9, player.equipped(EquipSlot.Weapon).amount)
        assertTrue(player.specialAttack)
    }

    @Test
    fun `Weapon degrading keeps the special attack on`() {
        val player = playerWithSpecial("vestas_longsword")

        player.start("under_attack", 8)
        assertTrue(player.inCombat)
        tick(2)

        assertEquals("vestas_longsword_degraded", player.equipped(EquipSlot.Weapon).id)
        assertTrue(player.specialAttack)
    }

    private fun playerWithSpecial(weapon: String, amount: Int = 1): Player {
        val player = createPlayer(emptyTile)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.experience.set(skill, Level.experience(99))
            player.levels.set(skill, 99)
        }
        player.equipment.set(EquipSlot.Weapon.index, weapon, amount)
        player.interfaceOption("combat_styles", "special_attack_bar", "Use")
        assertTrue(player.specialAttack)
        return player
    }

    private fun assertAttacksNormally(player: Player) {
        assertFalse(player.specialAttack)
        val npc = createNPC("giant_rat", emptyTile.addY(1))

        player.npcOption(npc, "Attack")
        tick(3)

        assertTrue(npc.hasClock("under_attack"))
        assertFalse(player.containsMessage("This weapon does not have a special attack."))
        assertEquals(MAX_SPECIAL_ATTACK, player.specialAttackEnergy)
    }
}

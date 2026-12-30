package content.skill.magic.spell

import WorldTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class AutocastTest : WorldTest() {

    private val weapon = EquipSlot.Weapon.index

    @Test
    fun `Autocast is kept while a staff degrades but not when changing weapon`() {
        val player = createPlayer()
        player.equipment.transaction { set(weapon, Item("ahrims_staff", 1)) }
        player["autocast_spell"] = "ice_barrage"
        player["autocast"] = 93

        player.equipment.transaction { set(weapon, Item("ahrims_staff_100", 22500)) }
        player.equipment.transaction { set(weapon, Item("ahrims_staff_100", 22499)) }
        assertEquals("ice_barrage", player.spell)

        player.equipment.transaction { set(weapon, Item("ancient_staff")) }
        assertFalse(player.contains("autocast"))
        assertEquals("", player.spell)
    }
}

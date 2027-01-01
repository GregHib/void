package content.area.kharidian_desert.al_kharid

import WorldTest
import content.entity.combat.hit.hit
import interfaceOption
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.client.instruction.InterfaceClosedInstruction
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

class OrbOfOculusTest : WorldTest() {

    private fun gazer(): Player {
        val player = createPlayer()
        player.equipment.set(EquipSlot.Weapon.index, "orb_of_oculus")
        player.interfaceOption("worn_equipment", "weapon_slot", "*", optionIndex = 1, Item("orb_of_oculus"))
        tick()
        return player
    }

    @Test
    fun `Gazing into the orb replaces the game frame`() {
        val player = gazer()

        assertTrue(player.hasOpen("orb_of_oculus"))
        assertFalse(player.hasOpen("toplevel"))
        assertFalse(player.hasOpen("inventory"))
    }

    @Test
    fun `Escape returns to the game frame`() = runBlocking {
        val player = gazer()

        player.instructions.send(InterfaceClosedInstruction)
        tick()

        assertFalse(player.hasOpen("orb_of_oculus"))
        assertTrue(player.hasOpen("toplevel"))
        assertTrue(player.hasOpen("inventory"))
        assertTrue(player.hasOpen("chat_box"))
    }

    @Test
    fun `The world map and character creation aren't closed by the client`() = runBlocking {
        for (screen in listOf("world_map", "character_creation")) {
            val player = createPlayer(name = screen)
            player.open(screen)

            player.instructions.send(InterfaceClosedInstruction)
            tick()

            assertTrue(player.hasOpen(screen))
        }
    }

    @Test
    fun `Being attacked ends the gaze`() {
        val player = gazer()
        val attacker = createPlayer()

        attacker.hit(player, offensiveType = "melee", damage = 1)
        tick(2)

        assertFalse(player.hasOpen("orb_of_oculus"))
        assertTrue(player.hasOpen("toplevel"))
    }
}

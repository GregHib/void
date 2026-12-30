package content.area.kandarin.seers_village

import WorldTest
import dialogueOption
import interfaceOption
import npcOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThormacTest : WorldTest() {

    @TestFactory
    fun `Enchant every kind of battlestaff`() = listOf("air", "water", "earth", "fire", "lava", "mud", "steam").map { element ->
        dynamicTest(element) {
            val player = customer()
            player.inventory.add("coins", 50_000)
            player.inventory.add("${element}_battlestaff")

            player.enchant("${element}_battlestaff")

            assertEquals(1, player.inventory.count("mystic_${element}_staff"))
            assertFalse(player.inventory.contains("${element}_battlestaff"))
            assertEquals(10_000, player.inventory.count("coins"))
            assertNull(player.menu)
        }
    }

    @TestFactory
    fun `The harder task headbands lower the price`() = mapOf(2 to 40_000, 3 to 27_000, 4 to 27_000).map { (tier, price) ->
        dynamicTest("headband $tier") {
            val player = customer()
            player.equipment.set(EquipSlot.Hat.index, "seers_headband_$tier")
            player.inventory.add("coins", price)
            player.inventory.add("fire_battlestaff")

            player.enchant("fire_battlestaff")

            assertTrue(player.inventory.contains("mystic_fire_staff"))
            assertFalse(player.inventory.contains("coins"))
        }
    }

    @Test
    fun `The staff is kept without enough coins`() {
        val player = customer()
        player.inventory.add("coins", 39_999)
        player.inventory.add("fire_battlestaff")

        player.enchant("fire_battlestaff")

        assertTrue(player.inventory.contains("fire_battlestaff"))
        assertEquals(39_999, player.inventory.count("coins"))
    }

    @Test
    fun `The chosen staff has to be carried`() {
        val player = customer()
        player.inventory.add("coins", 40_000)
        player.inventory.add("fire_battlestaff")

        player.enchant("air_battlestaff")

        assertTrue(player.inventory.contains("fire_battlestaff"))
        assertEquals(40_000, player.inventory.count("coins"))
        assertEquals("battlestaff_enchant", player.menu)
    }

    @Test
    fun `Staves aren't enchanted before the quest`() {
        val player = createPlayer(emptyTile)
        player["scorpion_catcher"] = "unstarted"

        player.talk()
        player.skipDialogues()

        assertNull(player.menu)
    }

    private fun customer(): Player {
        val player = createPlayer(emptyTile)
        player["scorpion_catcher"] = "completed"
        return player
    }

    private fun Player.talk() {
        val thormac = createNPC("thormac_sorcerers_tower", emptyTile.addY(1))
        npcOption(thormac, "Talk-to")
        tick(2)
    }

    private fun Player.enchant(battlestaff: String) {
        talk()
        skipDialogues()
        dialogueOption(2)
        skipDialogues()
        // The client sends the item shown by the button which was clicked
        interfaceOption("battlestaff_enchant", battlestaff, optionIndex = 0, item = Item(battlestaff))
        tick()
        if (dialogue != null) {
            skipDialogues()
        }
    }
}

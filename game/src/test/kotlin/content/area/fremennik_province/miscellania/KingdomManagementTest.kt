package content.area.fremennik_province.miscellania

import WorldTest
import containsMessage
import intEntry
import interfaceOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KingdomManagementTest : WorldTest() {

    private fun regent(royalTrouble: Boolean = true): Player {
        val player = createPlayer(emptyTile)
        player["throne_of_miscellania"] = "completed"
        if (royalTrouble) {
            player["royal_trouble"] = "completed"
        }
        player.open("kingdom_management")
        return player
    }

    private fun Player.press(component: String, option: String, times: Int = 1) {
        repeat(times) {
            interfaceOption("kingdom_management", component, option)
            tick()
        }
    }

    @Test
    fun `Fifteen subjects with up to ten on each job`() {
        val player = regent()
        assertEquals(15, player["kingdom_idle", 0])

        player.press("herbs_add", "Add", 12)
        assertEquals(10, player["kingdom_herbs", 0])
        assertEquals(5, player["kingdom_idle", 0])

        player.press("farm_add", "Add", 7)
        assertEquals(5, player["kingdom_farm", 0])
        assertEquals(0, player["kingdom_idle", 0])

        player.press("herbs_remove", "Remove", 12)
        assertEquals(0, player["kingdom_herbs", 0])
        assertEquals(10, player["kingdom_idle", 0])
    }

    @Test
    fun `Every job can be given and taken away`() {
        val player = regent()
        for (job in listOf("wood", "herbs", "fishing", "mining", "hardwood", "farm")) {
            player.press("${job}_add", "Add")
            assertEquals(1, player["kingdom_$job", 0], job)
            player.press("${job}_remove", "Remove")
            assertEquals(0, player["kingdom_$job", 0], job)
        }
    }

    @Test
    fun `Ten subjects and no Etceterian jobs before Royal Trouble`() {
        val player = regent(royalTrouble = false)
        assertEquals(10, player["kingdom_idle", 0])

        player.press("farm_add", "Add")
        player.press("hardwood_add", "Add")
        player.press("type_teak", "Mahogany, Teak or both?")

        assertEquals(0, player["kingdom_farm", 0])
        assertEquals(0, player["kingdom_hardwood", 0])
        assertEquals("mahogany", player["kingdom_hardwood_type", "mahogany"])
        assertEquals(10, player["kingdom_idle", 0])
    }

    @Test
    fun `Etceterian jobs don't hold up subjects without Royal Trouble`() {
        val player = regent(royalTrouble = false)
        player["kingdom_herbs"] = 10
        player["kingdom_farm"] = 5

        player.press("herbs_remove", "Remove")
        assertEquals(9, player["kingdom_herbs", 0])
        assertEquals(1, player["kingdom_idle", 0])

        player.press("mining_add", "Add", 2)
        assertEquals(1, player["kingdom_mining", 0])
        assertEquals(0, player["kingdom_idle", 0])
    }

    @Test
    fun `Etceterian jobs given before Royal Trouble was needed don't come back with it`() {
        val player = createPlayer(emptyTile)
        player["throne_of_miscellania"] = "completed"
        player["kingdom_farm"] = 10
        player["kingdom_hardwood"] = 5
        player.open("kingdom_management")
        assertEquals(10, player["kingdom_idle", 0])
        player.press("herbs_add", "Add", 10)

        player["royal_trouble"] = "completed"
        player.open("kingdom_management")

        assertEquals(10, player["kingdom_herbs", 0])
        assertEquals(0, player["kingdom_farm", 0])
        assertEquals(0, player["kingdom_hardwood", 0])
        assertEquals(5, player["kingdom_idle", 0])
    }

    @Test
    fun `Too many subjects at work can still be taken away`() {
        val player = regent(royalTrouble = false)
        player["kingdom_herbs"] = 10
        player["kingdom_mining"] = 5

        player.press("mining_remove", "Remove", 5)

        assertEquals(0, player["kingdom_mining", 0])
        assertEquals(0, player["kingdom_idle", 0])
    }

    @Test
    fun `Choose what each job gathers`() {
        val player = regent()

        player.press("cooked", "Cooked or raw fish?")
        assertTrue(player["kingdom_fishing_cooked", false])
        player.press("cooked_text", "Cooked or raw fish?")
        assertFalse(player["kingdom_fishing_cooked", false])

        player.press("type_both", "Mahogany, Teak or both?")
        assertEquals("both", player["kingdom_hardwood_type", "mahogany"])
        player.press("type_teak_text", "Mahogany, Teak or both?")
        assertEquals("teak", player["kingdom_hardwood_type", "mahogany"])

        player.press("crop_flax_text", "Herbs or Flax?")
        assertTrue(player["kingdom_herbs_flax", false])
        player.press("crop_herbs", "Herbs or Flax?")
        assertFalse(player["kingdom_herbs_flax", false])
    }

    private fun Player.enter(component: String, option: String, amount: Int) {
        press(component, option)
        skipDialogues()
        intEntry(amount)
        tick()
        if (dialogue != null) {
            skipDialogues()
        }
        tick()
    }

    @Test
    fun `Deposit into the coffers`() {
        val player = regent()
        player.inventory.add("coins", 1000)

        player.enter("deposit", "Deposit", 400)

        assertEquals(400, player["kingdom_coffers", 0])
        assertEquals(600, player.inventory.count("coins"))
        assertTrue(player.hasOpen("kingdom_management"))

        player.enter("deposit", "Deposit", 5000)
        assertEquals(1000, player["kingdom_coffers", 0])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Coffers only take up to their limit`() {
        for ((royalTrouble, limit) in listOf(true to 7_500_000, false to 5_000_000)) {
            val player = createPlayer(emptyTile, "limit_$limit")
            player["throne_of_miscellania"] = "completed"
            if (royalTrouble) {
                player["royal_trouble"] = "completed"
            }
            player.inventory.add("coins", 10_000_000)
            player.open("kingdom_management")

            player.enter("deposit", "Deposit", 10_000_000)

            assertEquals(limit, player["kingdom_coffers", 0])
            assertEquals(10_000_000 - limit, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Withdraw from the coffers`() {
        val player = regent()
        player["kingdom_coffers"] = 1000

        player.enter("withdraw", "Withdraw", 300)
        assertEquals(700, player["kingdom_coffers", 0])
        assertEquals(300, player.inventory.count("coins"))

        player.enter("withdraw", "Withdraw", 5000)
        assertEquals(0, player["kingdom_coffers", 0])
        assertEquals(1000, player.inventory.count("coins"))
    }

    @Test
    fun `Withdrawing without space keeps the coins in the coffers`() {
        val player = regent()
        player["kingdom_coffers"] = 1000
        player.inventory.add("shark", 28)

        player.enter("withdraw", "Withdraw", 300)

        assertEquals(1000, player["kingdom_coffers", 0])
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Negative amounts are ignored`() {
        val player = regent()
        player["kingdom_coffers"] = 1000
        player.inventory.add("coins", 1000)

        player.enter("deposit", "Deposit", -500)
        player.enter("withdraw", "Withdraw", -500)

        assertEquals(1000, player["kingdom_coffers", 0])
        assertEquals(1000, player.inventory.count("coins"))
    }

    @Test
    fun `Coffers can't be reached from afar`() {
        val player = regent()
        player["kingdom_remote"] = true
        player["kingdom_coffers"] = 1000

        player.press("withdraw", "Withdraw")

        assertTrue(player.containsMessage("coffers"))
        assertTrue(player.hasOpen("kingdom_management"))
    }
}

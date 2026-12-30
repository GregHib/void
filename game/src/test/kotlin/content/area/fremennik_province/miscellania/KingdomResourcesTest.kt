package content.area.fremennik_province.miscellania

import WorldTest
import content.entity.player.bank.bank
import dialogueOption
import interfaceOption
import npcOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KingdomResourcesTest : WorldTest() {

    // One day at full pay and approval
    private fun regent(name: String = "regent", points: Int = 1143): Player {
        val player = createPlayer(Tile(2499, 3856, 1), name)
        player["throne_of_miscellania"] = "completed"
        player["royal_trouble"] = "completed"
        player["kingdom_points"] = points
        return player
    }

    private fun ghrim() = createNPC("advisor_ghrim", Tile(2499, 3857, 1))

    private fun Player.collect(ghrim: NPC) {
        npcOption(ghrim, "Collect")
        tick(2)
        skipDialogues()
    }

    /**
     * https://runescape.wiki/w/Managing_Miscellania?oldid=3745236#Rewards
     */
    @Test
    fun `A day of work matches the most subjects can gather`() {
        setRandom(Random(1))
        val ghrim = ghrim()
        fun gathered(name: String, job: String, setup: Player.() -> Unit = {}): Player {
            val player = regent(name)
            player["kingdom_$job"] = 10
            setup(player)
            player.collect(ghrim)
            assertTrue(player.hasOpen("kingdom_resources"), name)
            assertEquals(0, player["kingdom_points", 0], name)
            return player
        }
        assertEquals(546, gathered("mining", "mining").bank.count("coal"))
        assertEquals(892, gathered("wood", "wood").bank.count("maple_logs"))
        assertEquals(1250, gathered("flax", "herbs") { set("kingdom_herbs_flax", true) }.bank.count("flax"))
        assertEquals(301, gathered("teak", "hardwood") { set("kingdom_hardwood_type", "teak") }.bank.count("teak_logs"))
        assertEquals(223, gathered("mahogany", "hardwood").bank.count("mahogany_logs"))
        val both = gathered("both", "hardwood") { set("kingdom_hardwood_type", "both") }
        assertEquals(both.bank.count("teak_logs"), both.bank.count("mahogany_logs"))

        val raw = gathered("raw", "fishing")
        assertEquals(440, raw.bank.count("raw_tuna"))
        assertEquals(132, raw.bank.count("raw_swordfish"))
        val cooked = gathered("cooked", "fishing") { set("kingdom_fishing_cooked", true) }
        assertEquals(440, cooked.bank.count("tuna"))
        assertEquals(0, cooked.bank.count("raw_tuna"))

        val herbs = gathered("herbs", "herbs")
        assertEquals(61, herbs.bank.items.filter { it.id.startsWith("grimy_") }.sumOf { it.amount })
        val farm = gathered("farm", "farm")
        assertTrue(farm.bank.items.filter { it.id.endsWith("_seed") }.sumOf { it.amount } in 470..485)
    }

    @Test
    fun `Bonus finds are given for every so many resources`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10
        player["kingdom_wood"] = 5

        player.collect(ghrim)

        assertEquals(3, player.bank.count("uncut_sapphire"))
        assertEquals(4, player.bank.count("birds_nest_seeds_1"))
    }

    @Test
    fun `Collected list is followed by the management interface`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10

        player.collect(ghrim)
        assertEquals(546, player.inventories.inventory("misc_resources_collected").count("coal"))

        player.close("kingdom_resources")
        assertFalse(player.inventories.contains("misc_resources_collected"))
        tick(2)
        player.skipDialogues()
        assertTrue(player.hasOpen("kingdom_management"))
    }

    @Test
    fun `Collected list isn't saved when disconnecting with it open`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10
        player.collect(ghrim)
        assertTrue(player.inventories.contains("misc_resources_collected"))

        Despawn.player(player)

        assertFalse(player.inventories.contains("misc_resources_collected"))
        assertEquals(546, player.bank.count("coal"))
    }

    @Test
    fun `Too little work for a whole fish is kept`() {
        val ghrim = ghrim()
        val player = regent(points = 15)
        player["kingdom_fishing"] = 1

        player.collect(ghrim)

        assertEquals(15, player["kingdom_points", 0])
        assertFalse(player.hasOpen("kingdom_resources"))
    }

    @Test
    fun `Collecting twice only gives resources once`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10

        player.collect(ghrim)
        player.close("kingdom_resources")
        tick(2)
        player.skipDialogues()
        player.close("kingdom_management")
        tick()
        player.collect(ghrim)

        assertEquals(546, player.bank.count("coal"))
        assertFalse(player.hasOpen("kingdom_resources"))
    }

    @Test
    fun `A full bank leaves resources to be collected later`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10
        fillBank(player)

        player.collect(ghrim)

        assertEquals(0, player.bank.count("coal"))
        assertEquals(1143, player["kingdom_points", 0])
        assertFalse(player.hasOpen("kingdom_resources"))
    }

    @Test
    fun `Resources are added to stacks in a full bank`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10
        player.bank.add("coal", 100)
        player.bank.add("uncut_sapphire", 1)
        fillBank(player)

        player.collect(ghrim)

        assertEquals(646, player.bank.count("coal"))
        assertEquals(0, player["kingdom_points", 0])
    }

    private fun fillBank(player: Player) {
        var id = 0
        while (player.bank.spaces > 0) {
            val item = ItemDefinitions.get(id++)
            if (item.stringId.isNotBlank() && item.notedTemplateId == -1 && item.stringId !in setOf("coal", "uncut_sapphire") && !player.bank.contains(item.stringId)) {
                player.bank.add(item.stringId)
            }
        }
    }

    @Test
    fun `Work is kept when no one has a job`() {
        val ghrim = ghrim()
        val player = regent()

        player.collect(ghrim)

        assertEquals(1143, player["kingdom_points", 0])
        assertFalse(player.hasOpen("kingdom_resources"))
    }

    @Test
    fun `Only as many subjects as the kingdom has are collected from`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_wood"] = 10
        player["kingdom_mining"] = 10
        player["kingdom_farm"] = 5

        player.collect(ghrim)

        assertEquals(892, player.bank.count("maple_logs"))
        assertEquals(273, player.bank.count("coal"))
        assertEquals(0, player.bank.items.count { it.id.endsWith("_seed") })
    }

    @Test
    fun `The largest amount of work can be collected`() {
        setRandom(Random(1))
        val ghrim = ghrim()
        for (job in listOf("herbs", "farm", "fishing")) {
            val player = regent("full_$job", Kingdom.MAX_POINTS)
            player["kingdom_$job"] = 10

            player.collect(ghrim)

            assertTrue(player.hasOpen("kingdom_resources"), job)
            assertEquals(0, player["kingdom_points", 0], job)
            assertTrue(player.bank.count("clue_scroll_easy") <= 1)
            val shown = player.inventories.inventory("misc_resources_collected")
            assertEquals(player.bank.items.count { it.isNotEmpty() }, shown.items.count { it.isNotEmpty() }, job)
        }
    }

    @Test
    fun `Ask Ghrim how the kingdom is faring`() {
        val ghrim = ghrim()
        val player = regent()
        player["kingdom_mining"] = 10

        player.npcOption(ghrim, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1) // How is the kingdom faring?
        player.skipDialogues()
        player.dialogueOption(1) // Yes, please.
        player.skipDialogues()

        assertTrue(player.hasOpen("kingdom_resources"))
        assertEquals(546, player.bank.count("coal"))
        assertEquals(0, player.inventory.count("coal"))
    }

    @Test
    fun `Manage opens the interface`() {
        val ghrim = ghrim()
        val player = regent()

        player.npcOption(ghrim, "Manage")
        tick(2)
        player.skipDialogues()

        assertTrue(player.hasOpen("kingdom_management"))
        player.interfaceOption("kingdom_management", "mining_add", "Add")
        assertEquals(1, player["kingdom_mining", 0])
    }

    @Test
    fun `Ghrim can't be managed with before the quest`() {
        val ghrim = ghrim()
        val player = createPlayer(Tile(2499, 3856, 1))

        assertEquals("advisor_ghrim_1", ghrim.def(player).stringId)
        assertFalse(ghrim.def(player).options.contains("Manage"))
    }
}

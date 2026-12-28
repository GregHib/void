package content.minigame.mobilising_armies

import WorldTest
import containsMessage
import interfaceOption
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import itemOption
import kotlinx.coroutines.runBlocking
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue.Dialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.resetCurrentTime
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.network.login.protocol.encode.clearCamera
import world.gregs.voidps.network.login.protocol.encode.moveCamera
import world.gregs.voidps.type.Tile
import java.util.concurrent.TimeUnit

class MobilisingArmiesCampTest : WorldTest() {

    @Test
    fun `Exchange commodities for investment credits`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val mal = createNPC("junior_cadet_mal_camp", Tile(2412, 2841))
        player.inventory.add("mithril_dagger", 2)
        player.inventory.add("mithril_dagger_noted", 10)
        player.inventory.add("fire_rune", 100)

        player.npcOption(mal, "Invest")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_invest"))
        assertTrue(player.hasOpen("mobilising_armies_invest_side"))
        player.offer("mithril_dagger", "Offer-All")
        player.offer("mithril_dagger_noted", "Offer-All")
        player.offer("fire_rune", "Offer-10")
        // Grand Exchange guide prices: 81 a dagger, 4 a rune
        assertEquals(12 * 81 + 10 * 4, player["mobilising_armies_offer_value", 0])
        assertEquals(90, player.inventory.count("fire_rune"))

        player.interfaceOption("mobilising_armies_invest", "offer", "Remove-5", item = Item("fire_rune", 10), slot = 3)
        assertEquals(12 * 81 + 5 * 4, player["mobilising_armies_offer_value", 0])

        player.interfaceOption("mobilising_armies_invest", "exchange", "Exchange")
        assertEquals(0, player["mobilising_armies_investment_credits", 0])
        player.interfaceOption("mobilising_armies_invest", "confirm_exchange", "Exchange")
        assertEquals(992, player["mobilising_armies_investment_credits", 0])
        assertEquals(0, player["mobilising_armies_offer_value", 0])
        assertEquals(95, player.inventory.count("fire_rune"))
        assertEquals(0, player.inventory.count("mithril_dagger_noted"))
    }

    @Test
    fun `The map table is viewed from above for a moment`() {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.CameraEncodersKt")
        val (player, client) = createClient("viewer", Tile(2412, 2835))
        for ((views, progress) in listOf(0, 38).withIndex()) {
            player["mobilising_armies_tutorial"] = progress
            val table = GameObjects.at(Tile(2409, if (progress == 0) 2834 else 2835)).first { it.def(player).name == "Map table" }
            player.objectOption(table, "View")
            tick(3)
            verify(exactly = 2 * (views + 1)) { client.moveCamera(any(), any(), any(), any(), any()) }
            verify(exactly = views) { client.clearCamera() }
            tick(10)
            verify(exactly = views + 1) { client.clearCamera() }
        }
        unmockkStatic("world.gregs.voidps.network.login.protocol.encode.CameraEncodersKt")
    }

    @Test
    fun `The scoreboard keeps the ten highest ranks across a restart`() {
        val players = (1..12).map { index ->
            val player = createPlayer(Tile(2412, 2840), "commander $index")
            // The last has yet to gain any rank
            player["mobilising_armies_rank"] = if (index == 12) 0 else index * 10
            player
        }
        Settings.load(mapOf("storage.disabled" to "false"))
        try {
            MobilisingArmiesScoreboard.entries.clear()
            for (player in players) {
                MobilisingArmiesScoreboard.record(player)
            }
            val expected = (11 downTo 2).map { "commander $it" to it * 10 }
            assertEquals(expected, MobilisingArmiesScoreboard.top())

            // The file is written off the game thread, with the eleventh for when one of the ten drops off
            runBlocking {
                MobilisingArmiesScoreboard.saving!!.join()
            }
            val saved = MobilisingArmiesScoreboard.entries.toList()
            MobilisingArmiesScoreboard.entries.clear()
            MobilisingArmiesScoreboard.load()
            assertEquals(saved, MobilisingArmiesScoreboard.entries)
            assertEquals(11, saved.size)
            assertEquals(expected, MobilisingArmiesScoreboard.top())
        } finally {
            Settings.load(mapOf("storage.disabled" to "true"))
            MobilisingArmiesScoreboard.entries.clear()
        }
    }

    @Test
    fun `Players who haven't played lately drop off the scoreboard`() {
        val days = Tables.int("mobilising_armies_battle.scoreboard_days.amount")
        val (first, second, third) = (1..3).map { index ->
            val player = createPlayer(Tile(2412, 2840), "commander $index")
            player["mobilising_armies_rank"] = index * 10
            player
        }
        var day = 100L
        setCurrentTime { TimeUnit.DAYS.toMillis(day) }
        try {
            MobilisingArmiesScoreboard.entries.clear()
            MobilisingArmiesScoreboard.record(first)
            MobilisingArmiesScoreboard.record(second)
            day += days - 1
            MobilisingArmiesScoreboard.record(third)
            assertEquals(listOf("commander 3" to 30, "commander 2" to 20, "commander 1" to 10), MobilisingArmiesScoreboard.top())

            // Playing again keeps a place, with the rank of the day
            first["mobilising_armies_rank"] = 25
            MobilisingArmiesScoreboard.record(first)
            day += 2
            assertEquals(listOf("commander 3" to 30, "commander 1" to 25), MobilisingArmiesScoreboard.top())
            val viewer = createPlayer(Tile(2412, 2841), "viewer")
            viewer.open("mobilising_armies_scoreboard")
            assertTrue(viewer.hasOpen("mobilising_armies_scoreboard"))

            // And a place lost is there again after the next battle
            MobilisingArmiesScoreboard.record(second)
            assertEquals(listOf("commander 3" to 30, "commander 1" to 25, "commander 2" to 20), MobilisingArmiesScoreboard.top())
            day += days + 1
            assertEquals(emptyList<Pair<String, Int>>(), MobilisingArmiesScoreboard.top())
        } finally {
            resetCurrentTime()
            MobilisingArmiesScoreboard.entries.clear()
        }
    }

    @Test
    fun `Dear commodities are worth their guide price`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val mal = createNPC("junior_cadet_mal_camp", Tile(2412, 2841))
        player.inventory.add("rune_chainbody")
        player.inventory.add("mithril_platebody")

        player.npcOption(mal, "Invest")
        tick(2)
        player.offer("rune_chainbody", "Offer")
        // https://runescape.wiki/w/Mobilising_Armies/Investments?oldid=3902035 lists 29,735 and 2,904
        assertEquals(29_800, player["mobilising_armies_offer_value", 0])
        player.offer("mithril_platebody", "Offer")
        assertEquals(29_800 + 2_960, player["mobilising_armies_offer_value", 0])
    }

    @Test
    fun `Search tells whether an item is a commodity`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val mal = createNPC("junior_cadet_mal_camp", Tile(2412, 2841))

        player.npcOption(mal, "Commodities")
        tick(2)
        player.interfaceOption("mobilising_armies_commodities", "search", "Search")
        assertEquals("mobilising_armies_commodities", player["item_search", ""])
        Dialogues.continueItem(player, "mithril_bolts")
        assertTrue(player.containsMessage("The item: Mithril bolts <col=00ff00>can</col> be exchanged"))
        assertFalse(player.contains("item_search"))

        player.interfaceOption("mobilising_armies_commodities", "search", "Search")
        Dialogues.continueItem(player, "dragon_battleaxe")
        assertTrue(player.containsMessage("The item: Dragon battleaxe <col=ff0000>cannot</col> be exchanged"))
    }

    @Test
    fun `Investment credits are capped and offered items are returned`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val mal = createNPC("junior_cadet_mal_camp", Tile(2412, 2841))
        player["mobilising_armies_investment_credits"] = 499_990
        player.inventory.add("fire_rune", 100)

        player.npcOption(mal, "Invest")
        tick(2)
        player.offer("fire_rune", "Offer-10")
        player.interfaceOption("mobilising_armies_invest", "exchange", "Exchange")
        player.interfaceOption("mobilising_armies_invest", "confirm_exchange", "Exchange")
        assertEquals(499_990, player["mobilising_armies_investment_credits", 0])

        player.close("mobilising_armies_invest")
        assertFalse(player.hasOpen("mobilising_armies_invest_side"))
        assertEquals(100, player.inventory.count("fire_rune"))
    }

    @Test
    fun `Only commodities can be offered`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val mal = createNPC("junior_cadet_mal_camp", Tile(2412, 2841))
        player.inventory.add("abyssal_whip")

        player.npcOption(mal, "Invest")
        tick(2)
        player.offer("abyssal_whip", "Offer")

        assertEquals(1, player.inventory.count("abyssal_whip"))
        assertEquals(0, player["mobilising_armies_offer_value", 0])
    }

    @Test
    fun `Recruit squads up to ten contracts`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val recruiter = createNPC("dwarven_recruiter_camp", Tile(2412, 2841))
        player["mobilising_armies_investment_credits"] = 2000

        player.npcOption(recruiter, "Recruit")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_squad_buy"))
        player.interfaceOption("mobilising_armies_squad_buy", "heavy", "Heavy (strong but slow)")
        player.interfaceOption("mobilising_armies_squad_buy", "add", "Add")
        player.interfaceOption("mobilising_armies_squad_buy", "add", "Add")
        player.interfaceOption("mobilising_armies_squad_buy", "buy", "Buy Squad")
        assertEquals(3, player.inventory.count("dwarf_squad_heavy"))
        assertEquals(1700, player["mobilising_armies_investment_credits", 0])

        // Eight more would make eleven
        repeat(5) {
            player.interfaceOption("mobilising_armies_squad_buy", "add", "Add")
        }
        player.interfaceOption("mobilising_armies_squad_buy", "buy", "Buy Squad")
        assertEquals(3, player.inventory.count("dwarf_squad_heavy"))
        assertEquals(1700, player["mobilising_armies_investment_credits", 0])

        player.interfaceOption("mobilising_armies_squad_buy", "subtract", "Subtract")
        player.interfaceOption("mobilising_armies_squad_buy", "light", "Light (fast but weak)")
        player.interfaceOption("mobilising_armies_squad_buy", "buy", "Buy Squad")
        assertEquals(7, player.inventory.count("dwarf_squad_light"))
        assertEquals(1000, player["mobilising_armies_investment_credits", 0])

        player["mobilising_armies_offer_value"] = 1
        player.interfaceOption("mobilising_armies_squad_buy", "buy", "Buy Squad")
        assertEquals(7, player.inventory.count("dwarf_squad_light"))
        assertEquals(1000, player["mobilising_armies_investment_credits", 0])
    }

    @Test
    fun `Manage changes a squad and resupplies a defeated one`() {
        val player = createPlayer(Tile(2412, 2840))
        player["mobilising_armies_tutorial"] = 38
        val recruiter = createNPC("goblin_recruiter_camp", Tile(2412, 2841))
        player["mobilising_armies_investment_credits"] = 120
        player.inventory.add("dwarf_squad_light")
        player.inventory.add("elf_squad_heavy_defeated")
        player.inventory.add("elf_squad_light_defeated")

        player.npcOption(recruiter, "Manage")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_squad_exchange"))
        assertFalse(player.hasOpen("inventory"))
        assertFalse(player.hasOpen("options"))
        player.interfaceOption("mobilising_armies_squad_exchange", "goblin", "Select Goblin")
        player.interfaceOption("mobilising_armies_squad_exchange", "heavy", "Select Heavy")
        player.interfaceOption("mobilising_armies_squad_exchange", "squad_2", "Select")
        assertEquals(2, player["mobilising_armies_squad_selected", 0])
        // A defeated squad can't be changed
        player.interfaceOption("mobilising_armies_squad_exchange", "dwarf", "Select Dwarf")
        assertEquals("unchanged", player["mobilising_armies_squad_race_2", "unchanged"])
        player.interfaceOption("mobilising_armies_squad_exchange", "resupply", "Select Resupply")
        player.interfaceOption("mobilising_armies_squad_exchange", "confirm_apply", "Apply Changes")

        assertEquals("goblin_squad_heavy", player.inventory[0].id)
        assertEquals("elf_squad_heavy", player.inventory[1].id)
        assertEquals("elf_squad_light_defeated", player.inventory[2].id)
        assertEquals(70, player["mobilising_armies_investment_credits", 0])
        assertEquals("unchanged", player["mobilising_armies_squad_race_1", "unchanged"])

        player.interfaceOption("mobilising_armies_squad_exchange", "confirm_resupply_all", "Resupply All")
        assertEquals("elf_squad_light", player.inventory[2].id)
        assertEquals(20, player["mobilising_armies_investment_credits", 0])

        player.close("mobilising_armies_squad_exchange")
        for (tab in listOf("inventory", "options", "modern_spellbook")) {
            assertTrue(player.hasOpen(tab), tab)
        }
    }

    @Test
    fun `Special units are limited to five`() {
        val player = createPlayer(Tile(2424, 2839))
        player["mobilising_armies_tutorial"] = 38
        player["mobilising_armies_investment_credits"] = 5000

        player.objectOption(GameObjects.find(Tile(2422, 2840), "mobilising_armies_special_units_table"), "Use")
        tick(3)
        assertTrue(player.hasOpen("mobilising_armies_special_units"))
        player.interfaceOption("mobilising_armies_special_units", "cannon_add", "Add")
        player.interfaceOption("mobilising_armies_special_units", "cannon_add", "Add")
        player.interfaceOption("mobilising_armies_special_units", "glider_add", "Add")
        repeat(3) {
            player.interfaceOption("mobilising_armies_special_units", "chinchompa_add", "Add")
        }
        assertEquals(2, player["mobilising_armies_buy_chinchompa", 0])
        player.interfaceOption("mobilising_armies_special_units", "chinchompa_subtract", "Subtract")
        player.interfaceOption("mobilising_armies_special_units", "distractor_add", "Add")
        player.interfaceOption("mobilising_armies_special_units", "buy", "Buy")

        // Two cannons at 300, a glider at 400, a chinchompa at 500 and a distractor at 600
        assertEquals(5000 - 2100, player["mobilising_armies_investment_credits", 0])
        assertEquals(2, player["mobilising_armies_cannon", 0])
        assertEquals(1, player["mobilising_armies_glider", 0])
        assertEquals(1, player["mobilising_armies_chinchompa", 0])
        assertEquals(1, player["mobilising_armies_distractor", 0])
        assertEquals(1, player.inventory.count("special_unit_contract"))

        player.interfaceOption("mobilising_armies_special_units", "barricade_add", "Add")
        player.interfaceOption("mobilising_armies_special_units", "buy", "Buy")
        assertEquals(0, player["mobilising_armies_barricade", 0])
        assertEquals(2900, player["mobilising_armies_investment_credits", 0])

        player.close("mobilising_armies_special_units")
        player.itemOption("View", "special_unit_contract")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_special_unit_contract"))
        assertEquals(2, player["mobilising_armies_contract_cannon", 0])
    }

    @Test
    fun `Read a squad contract`() {
        val player = createPlayer(Tile(2424, 2839))
        player["mobilising_armies_tutorial"] = 38
        player.inventory.add("elf_squad_heavy")

        player.itemOption("Read", "elf_squad_heavy")
        tick(2)

        assertTrue(player.hasOpen("mobilising_armies_squad_contract"))
        assertEquals("Race: Elf<br>Class: Heavy<br>Combat stat: 400<br>Life points: 9600<br>Discipline stat: 60", player["mobilising_armies_contract_stats", ""])
        assertEquals(5, player["mobilising_armies_contract_model", 0])
    }

    private fun Player.offer(item: String, option: String) {
        val slot = inventory.indexOf(item)
        interfaceOption("mobilising_armies_invest_side", "items", option, item = inventory[slot], slot = slot)
    }
}

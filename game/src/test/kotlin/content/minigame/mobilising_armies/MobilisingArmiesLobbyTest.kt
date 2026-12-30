package content.minigame.mobilising_armies

import WorldTest
import content.minigame.mobilising_armies.MobilisingArmiesGame.Companion.game
import dialogueOption
import intEntry
import interfaceOption
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.Tile

class MobilisingArmiesLobbyTest : WorldTest() {

    @Test
    fun `Entrance needs ten live contracts and nothing else carried`() {
        val player = commander()
        player.inventory.replace("dwarf_squad_light", "dwarf_squad_light_defeated")
        climbDown(player)
        assertFalse(player.hasOpen("mobilising_armies_scenario_select"))
        player.skipDialogues()

        player.inventory.replace("dwarf_squad_light_defeated", "dwarf_squad_light")
        player.inventory.add("coins", 10)
        climbDown(player)
        assertFalse(player.hasOpen("mobilising_armies_scenario_select"))
        // "You must only have squad and special unit contracts in your inventory if you wish to play."
        assertTrue(player.dialogue!!.startsWith("dialogue_message"))
        player.skipDialogues()

        player.inventory.replace("coins", "special_unit_contract")
        player.inventory.replace("dwarf_squad_light", "special_unit_contract")
        climbDown(player)
        assertFalse(player.hasOpen("mobilising_armies_scenario_select"))
        // "You need 10 squad contracts in order to play a game."
        assertEquals("dialogue_message1", player.dialogue)
        player.skipDialogues()

        player.inventory.replace("special_unit_contract", "dwarf_squad_light")
        climbDown(player)
        assertTrue(player.hasOpen("mobilising_armies_scenario_select"))
        assertEquals(1, player["mobilising_armies_scenario_unlocked", 0])
    }

    @Test
    fun `Junior Cadet Mina and the operators answer`() {
        val player = createPlayer(Tile(4000, 5920))
        val operator = createNPC("operator_lil", Tile(4001, 5920))
        player.npcOption(operator, "Talk-to")
        tick(2)
        player.skipDialogues()
        assertNull(player.dialogue)

        val mina = createNPC("junior_cadet_mina", Tile(4000, 5919))
        for (option in listOf(1, 2, 4, 5)) {
            player.npcOption(mina, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(option)
            if (player.dialogue != null) {
                player.skipDialogues()
            }
            assertNull(player.dialogue)
        }
        player["mobilising_armies_scores"] = List(16) { "" }
        player.npcOption(mina, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(3)
        assertTrue(player.hasOpen("mobilising_armies_scenario_scores"))
    }

    @Test
    fun `Locked scenarios can't be selected`() {
        val player = commander()
        climbDown(player)
        player.interfaceOption("mobilising_armies_scenario_select", "button2", "Select")
        tick(2)
        assertFalse(player.hasOpen("mobilising_armies_scenario_options"))

        player.interfaceOption("mobilising_armies_scenario_select", "button1", "Select")
        tick(2)
        assertTrue(player.hasOpen("mobilising_armies_scenario_options"))
        assertEquals("conflict", player["mobilising_armies_scenario", "none"])
    }

    @Test
    fun `Stake is limited by rank and credits`() {
        val player = commander()
        player["mobilising_armies_investment_credits"] = 50_000
        investment(player)

        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_10k", "Add Investment")
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_500", "Add Investment")
        assertEquals(10_000, player["mobilising_armies_stake", 0])
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_0", "Add Investment")
        assertEquals(0, player["mobilising_armies_stake", 0])
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_all", "Add Investment")
        assertEquals(10_000, player["mobilising_armies_stake", 0])

        player["mobilising_armies_rank"] = 150
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_all", "Add Investment")
        assertEquals(12_500, player["mobilising_armies_stake", 0])

        player["mobilising_armies_rank"] = 400
        player["mobilising_armies_investment_credits"] = 13_000
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_all", "Add Investment")
        assertEquals(13_000, player["mobilising_armies_stake", 0])
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_100", "Add Investment")
        assertEquals(13_000, player["mobilising_armies_stake", 0])
    }

    @Test
    fun `Formations unlock with rank`() {
        val player = commander()
        climbDown(player)
        player.interfaceOption("mobilising_armies_scenario_select", "button1", "Select")
        tick(2)
        player.interfaceOption("mobilising_armies_scenario_options", "formation_button", "Choose formation")
        assertTrue(player.hasOpen("mobilising_armies_formation"))
        player.interfaceOption("mobilising_armies_formation", "button4", "Select")
        player.interfaceOption("mobilising_armies_formation", "okbutton", "Accept Selection")
        tick(2)
        assertEquals(1, player["mobilising_armies_formation", 0])
        assertTrue(player.hasOpen("mobilising_armies_scenario_options"))

        player["mobilising_armies_rank"] = 51
        player.interfaceOption("mobilising_armies_scenario_options", "formation_button", "Choose formation")
        player.interfaceOption("mobilising_armies_formation", "text4", "Select")
        player.interfaceOption("mobilising_armies_formation", "okbutton", "Accept Selection")
        tick(2)
        assertEquals(4, player["mobilising_armies_formation", 0])
    }

    @Test
    fun `A game starts from the briefing room with one player`() {
        val mina = createNPC("junior_cadet_mina", Tile(4000, 5917))
        val player = commander()
        player["mobilising_armies_investment_credits"] = 5000
        investment(player)
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_1k", "Add Investment")
        player.interfaceOption("mobilising_armies_scenario_investment", "play_button", "Play")
        tick(2)

        assertTrue(player.tile in Areas["mobilising_armies_conflict_briefing_room"])
        assertTrue(player["mobilising_armies_waiting", false])
        assertTrue(player.hasOpen("mobilising_armies_waiting_room"))
        assertEquals(5000, player["mobilising_armies_investment_credits", 0])

        mina["mobilising_armies_countdown"] = 2
        tick(3)

        val game = player.game()
        assertNotNull(game)
        assertEquals(4000, player["mobilising_armies_investment_credits", 0])
        assertEquals(1000, player["mobilising_armies_stake", 0])
        assertFalse(player["mobilising_armies_waiting", false])
        assertFalse(player.hasOpen("mobilising_armies_waiting_room"))
        // The battle's own tabs took over from the briefing room's
        assertFalse(player.hasOpen("inventory"))
        assertTrue(player.hasOpen("mobilising_armies_side_command"))
        assertEquals("modern_spellbook", player["spell_book", ""])
        assertEquals(20, Squads.squads(game!!).size)
        assertEquals(10, Squads.squads(game, player["mobilising_armies_team", "none"]).size)
    }

    @Test
    fun `Playing with nothing staked asks first`() {
        val player = commander()
        investment(player)
        player.interfaceOption("mobilising_armies_scenario_investment", "play_button", "Play")
        tick(2)
        assertFalse(player["mobilising_armies_waiting", false])
        player.interfaceOption("mobilising_armies_scenario_investment", "confirm_play", "Play")
        tick(2)
        assertTrue(player["mobilising_armies_waiting", false])
    }

    @Test
    fun `Stairs out of the briefing room take the stake back`() {
        val player = commander()
        player["mobilising_armies_investment_credits"] = 5000
        investment(player)
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_1k", "Add Investment")
        player.interfaceOption("mobilising_armies_scenario_investment", "play_button", "Play")
        tick(2)

        // Only the social, options and music tabs are left in the briefing room
        assertFalse(player.hasOpen("inventory"))
        assertFalse(player.hasOpen("modern_spellbook"))
        assertTrue(player.hasOpen("options"))

        player.objectOption(GameObjects.find(Tile(3998, 5922), "mobilising_armies_stairs_up_2"), "Climb-up")
        tick(4)

        assertTrue(player.hasOpen("inventory"))
        assertTrue(player.hasOpen("modern_spellbook"))

        assertEquals(MobilisingArmiesGame.CAMP, player.tile)
        assertFalse(player["mobilising_armies_waiting", false])
        assertEquals(0, player["mobilising_armies_stake", 0])
        assertEquals(5000, player["mobilising_armies_investment_credits", 0])
        assertFalse(player.hasOpen("mobilising_armies_waiting_room"))
    }

    @Test
    fun `A huge typed stake doesn't wrap around`() {
        val player = commander()
        player["mobilising_armies_investment_credits"] = 5000
        investment(player)
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_10", "Add Investment")
        player.interfaceOption("mobilising_armies_scenario_investment", "offercount_set", "Add Investment")
        player.intEntry(Int.MAX_VALUE - 1)
        assertEquals(10, player["mobilising_armies_stake", 0])

        player["mobilising_armies_stake"] = -100
        player.interfaceOption("mobilising_armies_scenario_investment", "play_button", "Play")
        tick(2)
        assertFalse(player["mobilising_armies_waiting", false])
        assertEquals(0, player["mobilising_armies_stake", 0])
    }

    @Test
    fun `Logging out in a briefing room leads back up to the camp`() {
        val player = commander()
        investment(player)
        player.interfaceOption("mobilising_armies_scenario_investment", "confirm_play", "Play")
        tick(2)
        assertTrue(player.tile in Areas["mobilising_armies_conflict_briefing_room"])

        Despawn.player(player)

        assertEquals(MobilisingArmiesGame.CAMP, player.tile)
        assertFalse(player["mobilising_armies_waiting", false])
    }

    private fun commander(): Player {
        val player = createPlayer(Tile(2412, 2826))
        player["mobilising_armies_tutorial"] = 38
        for (type in listOf("dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "dwarf_heavy", "goblin_heavy", "goblin_heavy", "goblin_heavy", "elf_heavy", "elf_heavy", "elf_heavy")) {
            player.inventory.add(type.replace("_", "_squad_"))
        }
        player.inventory.replace("dwarf_squad_heavy", "dwarf_squad_light")
        return player
    }

    private fun climbDown(player: Player) {
        player.objectOption(GameObjects.find(Tile(2412, 2824), "mobilising_armies_briefing_room_entrance"), "Climb-down")
        tick(4)
    }

    private fun investment(player: Player) {
        climbDown(player)
        player.interfaceOption("mobilising_armies_scenario_select", "button1", "Select")
        tick(2)
        player.interfaceOption("mobilising_armies_scenario_options", "next_button", "Next")
        assertTrue(player.hasOpen("mobilising_armies_scenario_investment"))
    }
}

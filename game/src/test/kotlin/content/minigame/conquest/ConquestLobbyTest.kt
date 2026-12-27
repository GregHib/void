package content.minigame.conquest

import WorldTest
import containsMessage
import content.minigame.conquest.ConquestRecruitment.Companion.defaultSquad
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.instruction.MoveInventoryItem
import world.gregs.voidps.network.login.protocol.encode.interfaceSprite
import world.gregs.voidps.type.Tile

class ConquestLobbyTest : WorldTest() {

    @Test
    fun `Recruit troops within the squad's resources`() {
        val player = createPlayer(Tile(2626, 9049))
        player.objectOption(GameObjects.find(Tile(2625, 9049), "conquest_recruitment_blackboard"), "Recruit")
        tick(2)
        assertTrue(player.hasOpen("conquest_recruitment"))
        // New players are given the default squad
        player.interfaceOption("conquest_recruitment", "reset_troops", "Reset Troops")
        player.interfaceOption("conquest_recruitment", "reset_commands", "Reset Commands")

        player.interfaceOption("conquest_recruitment", "slot_3", "Select Slot")
        player.interfaceOption("conquest_recruitment", "champion", "Champion")

        assertEquals(3, player["conquest_recruit_slot", 0])
        assertEquals("champion", player["conquest_troop_3", "none"])
        assertEquals(800, player["conquest_squad_resources", 1000])

        for (slot in listOf(4, 5, 6, 7)) {
            player.interfaceOption("conquest_recruitment", "slot_$slot", "Select Slot")
            player.interfaceOption("conquest_recruitment", "champion", "Champion")
        }
        assertEquals(0, player["conquest_squad_resources", 1000])

        player.interfaceOption("conquest_recruitment", "slot_8", "Select Slot")
        player.interfaceOption("conquest_recruitment", "scout", "Scout")
        assertEquals("none", player["conquest_troop_8", "none"])

        player.interfaceOption("conquest_recruitment", "reset_troops", "Reset Troops")
        assertEquals("none", player["conquest_troop_3", "none"])
        assertEquals(1000, player["conquest_squad_resources", 1000])
    }

    @Test
    fun `Recruitment ticks the slot's troop or command`() {
        val player = createPlayer(Tile(2626, 9049))
        val client: Client = mockk(relaxed = true)
        player.client = client
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            player.objectOption(GameObjects.find(Tile(2625, 9049), "conquest_recruitment_blackboard"), "Recruit")
            tick(2)

            // The default squad's first slot is a scout
            player.interfaceOption("conquest_recruitment", "slot_1", "Select Slot")
            verify { client.interfaceSprite(component("scout_tick"), 3302) }
            verify { client.interfaceSprite(component("no_troop_tick"), 3303) }

            player.interfaceOption("conquest_recruitment", "no_troop", "No Troop")
            verify { client.interfaceSprite(component("no_troop_tick"), 3302) }
            verify { client.interfaceSprite(component("scout_tick"), 3303) }

            player.interfaceOption("conquest_recruitment", "command_slot_1", "Select Slot")
            verify { client.interfaceSprite(component("battle_cry_tick"), 3302) }

            player.interfaceOption("conquest_recruitment", "no_command", "No Command")
            verify { client.interfaceSprite(component("no_command_tick"), 3302) }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    private fun component(name: String): Int {
        val component = InterfaceDefinitions.getComponent("conquest_recruitment", name)!!
        return InterfaceDefinition.pack(1015, component.id and 0xffff)
    }

    @Test
    fun `Commands can't be taken twice`() {
        val player = createPlayer(Tile(2626, 9049))
        player.objectOption(GameObjects.find(Tile(2625, 9049), "conquest_recruitment_blackboard"), "Recruit")
        tick(2)
        player.interfaceOption("conquest_recruitment", "reset_troops", "Reset Troops")
        player.interfaceOption("conquest_recruitment", "reset_commands", "Reset Commands")

        player.interfaceOption("conquest_recruitment", "command_slot_1", "Select Slot")
        player.interfaceOption("conquest_recruitment", "bombard", "Bombard")
        player.interfaceOption("conquest_recruitment", "command_slot_2", "Select Slot")
        player.interfaceOption("conquest_recruitment", "bombard", "Bombard")

        assertEquals("bombard", player["conquest_command_1", "none"])
        assertEquals("none", player["conquest_command_2", "none"])
        assertEquals(800, player["conquest_squad_resources", 1000])
    }

    @Test
    fun `Default squad spends all resources`() {
        val player = createPlayer(Tile(2626, 9049))
        player.defaultSquad()

        assertEquals("scout", player["conquest_troop_1", "none"])
        assertEquals("champion", player["conquest_troop_10", "none"])
        assertEquals(35, player["conquest_position_10", 0])
        assertEquals("chastise", player["conquest_command_4", "none"])
        assertEquals(0, player["conquest_squad_resources", 1000])
    }

    @Test
    fun `Drag troops onto formation squares`() {
        val player = createPlayer(Tile(2626, 9051))
        player.defaultSquad()
        player.objectOption(GameObjects.find(Tile(2625, 9051), "conquest_formation_blackboard"), "Formation")
        tick(2)
        assertTrue(player.hasOpen("conquest_formation"))

        player.interfaceOption("conquest_formation", "reset", "Reset")
        assertEquals(0, player["conquest_position_1", 0])

        player.drag("troop_1", "square_20")
        assertEquals(20, player["conquest_position_1", 0])

        // Dropping onto an occupied square swaps the two troops
        player.drag("troop_2", "square_30")
        player.drag("square_30", "square_20")
        assertEquals(20, player["conquest_position_2", 0])
        assertEquals(30, player["conquest_position_1", 0])

        player.drag("square_20", "troop_5")
        assertEquals(0, player["conquest_position_2", 0])

        player.interfaceOption("conquest_formation", "default", "Default")
        assertEquals(5, player["conquest_position_1", 0])
    }

    @Test
    fun `Exchange commendations for experience and equipment`() {
        val player = createPlayer(Tile(2637, 2679))
        player["commendations"] = 300
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Ranged, Skill.Magic, Skill.Prayer)) {
            player.experience.set(skill, Level.experience(skill, 99))
        }
        val dorian = createNPC("knight_dorian_pest_control", Tile(2637, 2680))
        player.npcOption(dorian, "Exchange")
        tick(2)
        assertTrue(player.hasOpen("conquest_rewards"))

        val before = player.experience.get(Skill.Attack)
        player.interfaceOption("conquest_rewards", "attack_10", "Exchange-10")
        // Exchanging ten at once is worth 1% more
        assertEquals(before + 5656.0, player.experience.get(Skill.Attack), 0.1)
        assertEquals(290, player["commendations", 0])

        player.interfaceOption("conquest_rewards", "top", "Exchange")
        assertEquals(290, player["commendations", 0])
        player.interfaceOption("conquest_rewards", "confirm_yes", "Yes")
        assertEquals(40, player["commendations", 0])
        assertEquals(1, player.inventory.count("void_knight_top"))
        assertTrue(player.containsMessage("You exchange 250 Commendations for a Void knight top."))

        player.interfaceOption("conquest_rewards", "spinner_all", "Exchange-All")
        assertEquals(40, player["commendations", 0])
        assertTrue(player.containsMessage("You must have completed Wolf Whistle"))

        player["wolf_whistle"] = "completed"
        player.interfaceOption("conquest_rewards", "spinner_all", "Exchange-All")
        assertEquals(0, player["commendations", 0])
        assertEquals(20, player.inventory.count("spinner_charm"))
    }

    @Test
    fun `Exchange commendations for packs`() {
        val player = createPlayer(Tile(2637, 2679))
        player["commendations"] = 100
        val dorian = createNPC("knight_dorian_pest_control", Tile(2637, 2680))
        player.npcOption(dorian, "Exchange")
        tick(2)

        player.interfaceOption("conquest_rewards", "herb_pack", "Exchange")
        assertEquals(100, player["commendations", 0])
        assertTrue(player.containsMessage("You need a Herblore level of at least 25"))

        for (skill in listOf(Skill.Herblore, Skill.Mining, Skill.Farming)) {
            player.experience.set(skill, Level.experience(skill, 25))
        }
        player.interfaceOption("conquest_rewards", "herb_pack", "Exchange")
        player.interfaceOption("conquest_rewards", "confirm_yes", "Yes")
        assertEquals(70, player["commendations", 0])
        for (herb in listOf("harralander", "ranarr", "toadflax", "irit", "avantoe", "kwuarm")) {
            assertTrue(player.inventory.count("grimy_${herb}_noted") > 0)
        }

        player.interfaceOption("conquest_rewards", "mineral_pack", "Exchange")
        player.interfaceOption("conquest_rewards", "confirm_yes", "Yes")
        assertEquals(55, player["commendations", 0])
        assertEquals(25, player.inventory.count("coal_noted"))
        assertEquals(18, player.inventory.count("iron_ore_noted"))

        val before = player.inventory.count
        player.interfaceOption("conquest_rewards", "seed_pack", "Exchange")
        player.interfaceOption("conquest_rewards", "confirm_yes", "Yes")
        assertEquals(40, player["commendations", 0])
        assertTrue(player.inventory.count > before)
    }

    @Test
    fun `Void equipment needs combat levels`() {
        val player = createPlayer(Tile(2637, 2679))
        player["commendations"] = 300
        val dorian = createNPC("knight_dorian_pest_control", Tile(2637, 2680))
        player.npcOption(dorian, "Exchange")
        tick(2)

        player.interfaceOption("conquest_rewards", "gloves", "Exchange")

        assertFalse(player.contains("conquest_reward"))
        assertEquals(300, player["commendations", 0])
        assertTrue(player.containsMessage("You must have level 42 Attack"))
    }

    @Test
    fun `Pass through the challenge barrier`() {
        val player = createPlayer(Tile(2647, 9049))
        assertEquals("Trade with", player.options.get(4))

        player.objectOption(GameObjects.find(Tile(2647, 9047), "conquest_challenge_barrier"), "Pass")
        tick(4)
        assertEquals(Tile(2647, 9047), player.tile)
        assertEquals("Challenge", player.options.get(1))
        assertEquals(-1, player.options.indexOf("Trade with"))

        player.objectOption(GameObjects.find(Tile(2647, 9047), "conquest_challenge_barrier"), "Pass")
        tick(3)
        assertEquals(Tile(2647, 9048), player.tile)
        assertEquals(-1, player.options.indexOf("Challenge"))
        assertEquals("Trade with", player.options.get(4))
    }

    @Test
    fun `Pass through the auto-matching barrier`() {
        val player = createPlayer(Tile(2647, 9052))

        player.objectOption(GameObjects.find(Tile(2647, 9054), "conquest_auto_matching_barrier"), "Pass")
        tick(4)
        assertEquals(Tile(2647, 9054), player.tile)

        player.objectOption(GameObjects.find(Tile(2647, 9054), "conquest_auto_matching_barrier"), "Pass")
        tick(3)
        assertEquals(Tile(2647, 9053), player.tile)
    }

    @Test
    fun `Lobby shows the conquest ranking`() {
        val player = createPlayer(Tile(2646, 2673))

        player.tele(Tile(2634, 9049))
        tick(2)
        assertTrue(player.hasOpen("conquest_ranking_overlay"))
        assertEquals("Ranking", player.options.get(5))

        player.tele(Tile(2646, 2673))
        tick(2)
        assertFalse(player.hasOpen("conquest_ranking_overlay"))
        assertEquals(-1, player.options.indexOf("Ranking"))
    }

    private fun Player.drag(from: String, to: String) {
        val source = InterfaceDefinitions.getComponent("conquest_formation", from)!!.id
        val target = InterfaceDefinitions.getComponent("conquest_formation", to)!!.id
        get<InstructionHandlers>().handle(
            this,
            MoveInventoryItem(
                InterfaceDefinition.id(source),
                InterfaceDefinition.componentId(source),
                -1,
                -1,
                InterfaceDefinition.id(target),
                InterfaceDefinition.componentId(target),
                -1,
                -1,
            ),
        )
    }
}

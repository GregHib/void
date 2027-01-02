package content.minigame.conquest

import WorldTest
import containsMessage
import content.minigame.conquest.ConquestBoard.Companion.boardTile
import content.minigame.conquest.ConquestBoard.Companion.troops
import dialogueOption
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import walk
import world.gregs.voidps.engine.client.instruction.handle.interactOn
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class ConquestTutorialTest : WorldTest() {

    @Test
    fun `Low level players can't take the tutorial`() {
        val player = createPlayer(Tile(2637, 2675))
        player.combatLevel = 39
        val ethar = createNPC("captain_ethar_pest_control", Tile(2637, 2676))

        player.npcOption(ethar, "Talk-to")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()

        assertNull(player["conquest_tutorial"])
    }

    @Test
    fun `Complete the conquest tutorial`() {
        val player = startTutorial()
        val origin = player.tile
        assertEquals("welcome", stage(player))
        assertTrue(player.hasOpen("conquest_tutorial_chatbox"))
        assertTrue(player.hasOpen("conquest_turn_options"))
        assertTrue(player.hasOpen("conquest_commands"))
        assertEquals(14, player.troops().size)

        // Clicks before they're covered are refused
        player.walk(origin.addY(-3))
        tick()
        assertTrue(player.containsMessage("Moving troops will be covered later in the tutorial."))
        assertEquals(origin, player.tile)
        player.npcOption(troop(player, "conq_scout_dark"), "Details")
        tick()
        assertTrue(player.containsMessage("Troop details will be covered later in the tutorial."))

        continueTo(player, "details")
        assertTrue(player.hasOpen("conquest_tutorial_instructions"))
        player.npcOption(troop(player, "conq_scout_dark"), "Select")
        tick()
        assertTrue(player.containsMessage("Selecting troops will be covered later on in the tutorial."))

        player.npcOption(troop(player, "conq_scout_dark"), "Details")
        tick()
        assertEquals("details_info", stage(player))
        assertEquals(6, player["conquest_troop_details_movement", 0])

        continueTo(player, "select_scout")
        val scout = troop(player, "conq_scout_dark")
        player.npcOption(scout, "Select")
        tick()
        assertEquals("movement_phase", stage(player))
        assertTrue(floor(player, 2675, 9049)!!.endsWith("_blue"))

        continueTo(player, "move_scout")
        player.walk(player.boardTile(2675, 9049))
        tick(6)
        assertEquals(player.boardTile(2675, 9049), scout.tile)
        assertEquals("combat_phase", stage(player))
        assertFalse(floor(player, 2675, 9049)!!.endsWith("_blue"))

        continueTo(player, "end_turn")
        player.interfaceOption("conquest_turn_options", "end_phase", "End Phase")
        assertTrue(player.containsMessage("You do not need to end the current phase yet."))
        player.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        assertEquals("opponent_turn", stage(player))
        tick(15)
        assertEquals("closing_in", stage(player))
        assertEquals(player.boardTile(2668, 9052), troop(player, "conq_scout_light").tile)

        continueTo(player, "select_archer")
        player.npcOption(scout, "Select")
        tick()
        assertTrue(player.containsMessage("Try selecting your Archer for now."))
        val archer = troop(player, "conq_archer_dark")
        player.npcOption(archer, "Select")
        tick()
        assertEquals("archer_out_of_range", stage(player))

        continueTo(player, "move_archer")
        player.walk(player.boardTile(2668, 9044))
        tick()
        assertTrue(player.containsMessage("The enemy Scout is not within your troop's attack range."))
        player.walk(player.boardTile(2670, 9046))
        tick(5)
        assertEquals(player.boardTile(2670, 9046), archer.tile)
        assertEquals("good_work", stage(player))

        continueTo(player, "attack_scout")
        player.npcOption(troop(player, "conq_scout_light"), "Attack")
        tick(6)
        assertEquals("officer", stage(player))
        assertNull(player.troops().firstOrNull { it.id == "conq_scout_light" })

        continueTo(player, "end_turn_again")
        player.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick(18)
        assertEquals("commands_used", stage(player))

        continueTo(player, "use_battle_cry")
        player.interactOn(archer, "conquest_commands", "command_3")
        tick()
        assertTrue(player.containsMessage("You do not need to use this Command during the tutorial."))
        player.interactOn(archer, "conquest_commands", "command_1")
        tick()
        assertTrue(player.containsMessage("You use Battle Cry on your Archer."))
        assertEquals(300, archer["conquest_damage", 0])
        assertEquals("sterling", stage(player))

        continueTo(player, "reselect_archer")
        player.npcOption(archer, "Select")
        tick()
        continueTo(player, "skip_attack")
        player.npcOption(troop(player, "conq_knight_light"), "Attack")
        tick(6)
        assertEquals("broken_advance", stage(player))
        assertNull(player.troops().firstOrNull { it.id == "conq_knight_light" })

        continueTo(player, "dismissed")
        player.interfaceOption("conquest_tutorial_chatbox", "continue", "Continue")
        tick()

        assertNull(player["conquest_tutorial"])
        assertTrue(player["conquest_tutorial_complete", false])
        assertEquals(Tile(2630, 9051), player.tile)
        assertFalse(player.hasOpen("conquest_turn_options"))
        assertTrue(player.hasOpen("inventory"))
    }

    @Test
    fun `Exit the tutorial at any time`() {
        val player = startTutorial {
            set("conquest_command_1", "bombard")
        }
        assertEquals("battle_cry", player["conquest_command_1", "none"])
        assertTrue(player.appearance.hidden)

        player.interfaceOption("conquest_diplomacy", "resign", "Resign")
        tick()

        assertNull(player["conquest_tutorial"])
        assertEquals(Tile(2630, 9051), player.tile)
        assertFalse(player.hasOpen("conquest_tutorial_chatbox"))
        assertFalse(player.appearance.hidden)
        // The squad's own Commands are given back
        assertEquals("bombard", player["conquest_command_1", "none"])
    }

    @Test
    fun `Troops face the opposing side`() {
        val player = startTutorial()

        for (troop in player.troops()) {
            val expected = if (troop["conquest_side", ""] == "dark") Direction.NORTH else Direction.SOUTH
            assertEquals(expected, troop.direction, troop.id)
            // Instance coordinates are low, the face target must not go negative
            assertTrue(troop.visuals.face.targetY >= 0, troop.id)
        }
    }

    @Test
    fun `Can't change graphics settings mid tutorial`() {
        val player = startTutorial()

        player.interfaceOption("options", "graphics", "Graphics Settings")
        tick()

        assertFalse(player.hasOpen("graphics_options"))
        assertTrue(player.hasOpen("conquest_tutorial_chatbox"))
    }

    @Test
    fun `Exiting during the opponent's turn doesn't resume the tutorial`() {
        val player = startTutorial()
        continueTo(player, "details")
        player.npcOption(troop(player, "conq_scout_dark"), "Details")
        tick()
        continueTo(player, "select_scout")
        player.npcOption(troop(player, "conq_scout_dark"), "Select")
        tick()
        continueTo(player, "move_scout")
        player.walk(player.boardTile(2675, 9049))
        tick(6)
        continueTo(player, "end_turn")
        player.interfaceOption("conquest_turn_options", "end_turn", "End Turn")
        tick(4)

        player.interfaceOption("conquest_diplomacy", "resign", "Resign")
        tick(15)

        assertNull(player["conquest_tutorial"])
        assertNull(player["conquest_phase"])
        assertFalse(player.hasOpen("conquest_tutorial_chatbox"))
        assertEquals(Tile(2630, 9051), player.tile)
    }

    private fun startTutorial(setup: Player.() -> Unit = {}): Player {
        val player = createPlayer(Tile(2637, 2675))
        player.setup()
        player.combatLevel = 100
        val ethar = createNPC("captain_ethar_pest_control", Tile(2637, 2676))
        player.npcOption(ethar, "Talk-to")
        tick(1)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        tick(4)
        assertNotNull(player["conquest_tutorial"])
        return player
    }

    private fun stage(player: Player): String? = player["conquest_tutorial"]

    private fun troop(player: Player, id: String): NPC = player.troops().first { it.id == id }

    private fun floor(player: Player, x: Int, y: Int): String? = GameObjects.getLayer(player.boardTile(x, y), ObjectLayer.GROUND_DECORATION)?.id

    private fun continueTo(player: Player, target: String) {
        var count = 0
        while (stage(player) != target) {
            check(count++ < 60) { "Stuck at stage ${stage(player)}" }
            val id = if (player.hasOpen("conquest_tutorial_chatbox")) "conquest_tutorial_chatbox" else "conquest_tutorial_instructions"
            player.interfaceOption(id, "continue", "Continue")
            tick()
        }
    }
}

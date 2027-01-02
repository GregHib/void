package content.area.misthalin.tutorial_island

import WorldTest
import content.entity.player.starterKit
import dialogueOption
import interfaceOption
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verifyOrder
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.encode.openInterface
import world.gregs.voidps.type.Tile

class TutorialDepartureTest : WorldTest() {

    private val exit get() = Tile(Settings["world.start.tutorial.exit.x", 0], Settings["world.start.tutorial.exit.y", 0], Settings["world.start.tutorial.exit.level", 0])

    @Test
    fun `Terrova sends the player to the final stage rather than teleporting them`() {
        val player = createPlayer(Tile(3142, 3088)) { it.startTutorial(67) }
        val instructor = createNPC("magic_instructor", Tile(3141, 3088))

        player.npcOption(instructor, "Talk-to")
        tick(3)
        player.skipDialogues()
        player.dialogueOption(1) // "Yes."
        player.skipDialogues()
        tick(3)

        assertEquals(TutorialIsland.lastStage, player.tutorialStage)
        assertTrue(player.inTutorial, "the tutorial ends when Home Teleport is cast, not before")
    }

    @Test
    fun `Casting Home Teleport on the final stage ends the tutorial`() {
        val player = createPlayer(Tile(3142, 3088)) { it.startTutorial(TutorialIsland.lastStage) }

        player.interfaceOption("modern_spellbook", "lumbridge_home_teleport", "Cast")
        tick(40)

        assertFalse(player.inTutorial)
        assertTrue(player["tutorial_complete", false])
        assertEquals("completed", player["unstable_foundations", ""])
        assertTrue(player.inventory.contains("bronze_hatchet"), "starter kit missing")
        // The spell does the travelling, landing in the lumbridge_teleport area.
        assertTrue(player.tile.x in 3221..3222 && player.tile.y in 3217..3220, "expected Lumbridge, was ${player.tile}")
    }

    @Test
    fun `Chat keeps updating after the tutorial ends`() {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        try {
            val (player, client) = createClient("leaver", Tile(3142, 3088))
            player.startTutorial(TutorialIsland.lastStage)
            tick(3) // Logging in reloads the chat too

            player.interfaceOption("modern_spellbook", "lumbridge_home_teleport", "Cast")
            tick(40)

            assertFalse(player.inTutorial)
            // The client hangs the hooks which redraw the chat on the filter buttons when it loads the chat
            verifyOrder {
                client.openInterface(any(), any(), InterfaceDefinitions.get("filter_buttons").id)
                client.openInterface(any(), any(), InterfaceDefinitions.get("chat_background").id)
            }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        }
    }

    @Test
    fun `Home Teleport stays blocked before the final stage`() {
        val start = Tile(3142, 3088)
        val player = createPlayer(start) { it.startTutorial(66) } // spellbook unlocked, but not the last stage

        player.interfaceOption("modern_spellbook", "lumbridge_home_teleport", "Cast")
        tick(40)

        assertTrue(player.inTutorial)
        assertEquals(start, player.tile)
    }

    @Test
    fun `Skipping through the guide sends the player straight to the exit tile`() {
        settings.setProperty("world.start.tutorial.skippable", "true")
        try {
            val player = createPlayer(Tile(3095, 3107)) { it.startTutorial(0) }
            val guide = createNPC("runescape_guide", Tile(3094, 3107))

            player.npcOption(guide, "Talk-to")
            tick(3)
            player.skipDialogues()
            player.dialogueOption(2) // "No, send me to the mainland."
            player.skipDialogues()
            tick(20)

            assertFalse(player.inTutorial)
            assertEquals(exit, player.tile)
            assertTrue(player.inventory.contains("bronze_hatchet"))
            assertEquals("completed", player["unstable_foundations", ""])
            assertEquals("completed", player["introducing_explorer_jack_task", ""])
        } finally {
            settings.setProperty("world.start.tutorial.skippable", "false")
        }
    }

    @Test
    fun `Leaving grants the starter kit exactly once`() {
        val player = createPlayer(Tile(3142, 3088)) { it.startTutorial(67) }

        starterKit(player)
        starterKit(player)

        assertEquals(1, player.inventory.count("bronze_hatchet"))
    }

    private fun Player.startTutorial(stage: Int) {
        set("tutorial_stage", stage)
        set("tutorial_designed", true)
    }
}

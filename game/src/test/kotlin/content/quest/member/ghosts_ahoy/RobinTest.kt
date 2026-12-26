package content.quest.member.ghosts_ahoy

import WorldTest
import containsMessage
import dialogueOption
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class RobinTest : WorldTest() {

    private val runes = listOf(
        "air_rune",
        "mind_rune",
        "water_rune",
        "earth_rune",
        "fire_rune",
        "body_rune",
        "cosmic_rune",
        "chaos_rune",
        "nature_rune",
        "death_rune",
    )

    @Test
    fun `A game costs 25 coins and is played with one of each rune`() {
        val player = startGame()

        assertTrue(player.hasOpen("ahoy_runedraw"))
        assertEquals(475, player.inventory.count("coins"))
        assertEquals(2, player["ahoy_subquest_bow", 0])
        val bag: List<String> = player["ahoy_runedraw_bag", emptyList()]
        assertEquals(10, bag.size)
        assertEquals(runes.toSet(), bag.toSet())
    }

    @Test
    fun `Can't play without the stake`() {
        val player = createPlayer(Tile(3672, 3492))
        player["ahoy_subquest_bow"] = 1
        player.inventory.add("coins", 24)
        talk(player)
        player.dialogueOption(1)
        player.skipDialogues()

        assertFalse(player.hasOpen("ahoy_runedraw"))
        assertEquals(24, player.inventory.count("coins"))
        assertEquals(1, player["ahoy_subquest_bow", 0])
    }

    @Test
    fun `Both sides draw in turn from the same bag`() {
        val player = startGame("air_rune", "nature_rune", "mind_rune", "water_rune")

        player.draw()
        player.draw()

        assertEquals(3, player["ahoy_player_runedraw_sum", 0])
        assertEquals(12, player["ahoy_robin_runedraw_sum", 0])
        assertNull(player.get<String>("ahoy_runedraw_outcome"))
    }

    @Test
    fun `Drawing the death rune loses`() {
        val player = startGame("death_rune")

        player.draw()

        assertEquals("loss", player["ahoy_runedraw_outcome", ""])
        assertEquals(2, player["ahoy_subquest_bow", 0])
        assertTrue(player.containsMessage("You've lost the game of Runedraw."))
    }

    @Test
    fun `Robin drawing the death rune wins`() {
        val player = startGame("air_rune", "death_rune")

        player.draw()

        assertEquals("win", player["ahoy_runedraw_outcome", ""])
        assertEquals(3, player["ahoy_subquest_bow", 0])
        assertTrue(player.containsMessage("You've won the game of Runedraw!"))
    }

    @Test
    fun `Holding while behind loses without Robin drawing again`() {
        val player = startGame("air_rune", "nature_rune", "death_rune")

        player.draw()
        player.hold()

        assertEquals("loss", player["ahoy_runedraw_outcome", ""])
        assertEquals(1, player["ahoy_robin_runedraw_turn", 0])
    }

    @Test
    fun `Robin draws until he passes a held score`() {
        val player = startGame("nature_rune", "air_rune", "mind_rune", "chaos_rune")

        player.draw()
        player.hold()
        tick(10)

        assertEquals("loss", player["ahoy_runedraw_outcome", ""])
        assertEquals(9, player["ahoy_player_runedraw_sum", 0])
        assertEquals(11, player["ahoy_robin_runedraw_sum", 0])
        assertEquals(3, player["ahoy_robin_runedraw_turn", 0])
    }

    @Test
    fun `Holding in the lead with only the death rune left wins`() {
        val player = startGame(
            "nature_rune",
            "air_rune",
            "chaos_rune",
            "mind_rune",
            "cosmic_rune",
            "water_rune",
            "earth_rune",
            "fire_rune",
            "body_rune",
            "death_rune",
        )

        repeat(3) { player.draw() }
        player.hold()
        tick(20)

        assertEquals("win", player["ahoy_runedraw_outcome", ""])
        assertEquals(24, player["ahoy_player_runedraw_sum", 0])
        assertEquals(21, player["ahoy_robin_runedraw_sum", 0])
    }

    @Test
    fun `Closing while Robin is thinking is a resignation`() {
        val player = startGame("nature_rune", "death_rune")

        player.interfaceOption("ahoy_runedraw", "runedraw_btn_draw", "Draw")
        tick(1)
        player.closeMenu()
        tick(6)

        assertTrue(player.containsMessage("Your resignation from the game of Runedraw has been treated as a loss."))
        assertEquals("loss", player["ahoy_runedraw_outcome", ""])
        assertEquals(2, player["ahoy_subquest_bow", 0])
        assertEquals(0, player["ahoy_robin_runedraw_turn", 0])
    }

    @Test
    fun `Buttons do nothing once the game is over`() {
        val player = startGame("air_rune", "death_rune")
        player.draw()

        player.draw()
        player.hold()

        assertEquals(3, player["ahoy_subquest_bow", 0])
        assertEquals(1, player["ahoy_player_runedraw_turn", 0])
        assertEquals("win", player["ahoy_runedraw_outcome", ""])
    }

    @Test
    fun `Robin signs a longbow after losing four games`() {
        val player = startGame("air_rune", "death_rune")
        player.inventory.add("oak_longbow")

        repeat(4) { game ->
            player.draw()
            player.closeMenu()
            tick(1)
            player.skipDialogues()
            if (game < 3) {
                player.dialogueOption(1)
                player.skipDialogues()
                player["ahoy_runedraw_bag"] = listOf("air_rune", "death_rune")
            }
        }

        assertEquals(7, player["ahoy_subquest_bow", 0])
        assertEquals(1, player.inventory.count("signed_oak_bow"))
        assertEquals(0, player.inventory.count("oak_longbow"))
        assertEquals(400, player.inventory.count("coins"))
    }

    @Test
    fun `Robin's debt is remembered without a game this session`() {
        val player = createPlayer(Tile(3672, 3492))
        player["ahoy_subquest_bow"] = 4
        talk(player)

        assertFalse(player.containsMessage("Your resignation"))
        assertNull(player.get<String>("ahoy_runedraw_outcome"))
        assertEquals("dialogue_multi3", player.dialogue)
    }

    @Test
    fun `No more games are offered after the quest`() {
        val player = createPlayer(Tile(3672, 3492))
        player["ahoy_subquest_bow"] = 8
        player.inventory.add("coins", 25)
        talk(player)

        assertNull(player.dialogue)
        assertEquals(25, player.inventory.count("coins"))
    }

    /**
     * Starts a first game with the next runes in the bag being [order]
     */
    private fun startGame(vararg order: String): Player {
        val player = createPlayer(Tile(3672, 3492))
        player["ahoy_subquest_bow"] = 1
        player.inventory.add("coins", 500)
        talk(player)
        player.dialogueOption(1)
        player.skipDialogues()
        if (order.isNotEmpty()) {
            player["ahoy_runedraw_bag"] = order.toList()
        }
        return player
    }

    private fun talk(player: Player) {
        val robin = createNPC("ahoy_robin", Tile(3672, 3491))
        player.npcOption(robin, "Talk-To")
        tick(1)
        player.skipDialogues()
    }

    private fun Player.draw() {
        interfaceOption("ahoy_runedraw", "runedraw_btn_draw", "Draw")
        tick(5)
    }

    private fun Player.hold() {
        interfaceOption("ahoy_runedraw", "runedraw_btn_hold", "Hold")
        tick(5)
    }
}

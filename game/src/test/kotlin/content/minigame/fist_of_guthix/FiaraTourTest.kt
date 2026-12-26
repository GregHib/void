package content.minigame.fist_of_guthix

import WorldTest
import content.entity.combat.hit.directHit
import dialogueOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

internal class FiaraTourTest : WorldTest() {

    private val lobby = Tile(1713, 5600)

    /**
     * Continues the conversation until [done], always picking the first option
     */
    private fun talk(done: (Player) -> Boolean): Player {
        val player = createPlayer(lobby)
        player["fist_of_guthix_seen_fiara_introduction"] = true
        player.npcOption(createNPC("fiara", Tile(1714, 5602)), "Talk-to")
        tick(3)
        var limit = 300
        while (!done(player)) {
            check(limit-- > 0) { "Tour never finished: ${player.dialogue}" }
            val id = player.dialogue
            if (id != null) {
                player.dialogueOption(if (id.startsWith("dialogue_multi")) "line1" else "continue")
            }
            tick()
        }
        return player
    }

    @Test
    fun `Fiara shows new players around the arena`() {
        val player = talk { it.unseen }

        assertTrue(player.tile in Areas["fist_of_guthix_arena"])
    }

    @Test
    fun `Players return to the lobby after the tour`() {
        val player = talk { it["fist_of_guthix_tutorial_complete", false] }

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertFalse(player.unseen)
        assertTrue(player["fist_of_guthix_completed_fiara_what_is_this_place_dialogue", false])
    }

    @Test
    fun `Walking away ends the tour`() {
        val player = talk { it.unseen }
        tick(4)

        player.walk(player.tile.addX(2))
        tick(2)

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertFalse(player.unseen)
        assertEquals(null, player.dialogue)
    }

    @Test
    fun `Being hurt as the tour starts ends it`() {
        val player = talk { it.unseen }

        player.directHit(10)
        tick(10)

        assertTrue(player.tile in Areas["fist_of_guthix_lobby"])
        assertFalse(player.unseen)
        assertEquals(null, player.dialogue)
        assertFalse(player.interfaces.contains("fade_in"))
        assertFalse(player["fist_of_guthix_tutorial_complete", false])
    }
}

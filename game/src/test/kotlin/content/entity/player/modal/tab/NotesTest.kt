package content.entity.player.modal.tab

import WorldTest
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player

class NotesTest : WorldTest() {

    @Test
    fun `Deleting the only note deselects it`() {
        val player = createPlayer()
        player.notes(1, selected = 0)

        player.interfaceOption("notes", "delete", "Delete")

        assertFalse(player.contains("note_0"))
        assertEquals(-1, player["selected_note", -1])
    }

    @Test
    fun `Deleting the last note selects the one before it`() {
        val player = createPlayer()
        player.notes(3, selected = 2)

        player.interfaceOption("notes", "delete", "Delete")

        assertFalse(player.contains("note_2"))
        assertEquals(1, player["selected_note", -1])
    }

    @Test
    fun `Deleting an earlier note keeps the selection on a note that exists`() {
        val player = createPlayer()
        player.notes(3, selected = 2)

        player.interfaceOption("notes", "notes", "Delete", slot = 0)

        assertEquals("note 2", player["note_1", ""])
        assertEquals(1, player["selected_note", -1])
    }

    @Test
    fun `Deleting an unselected last note keeps the selection`() {
        val player = createPlayer()
        player.notes(2, selected = 0)

        player.interfaceOption("notes", "notes", "Delete", slot = 1)

        assertFalse(player.contains("note_1"))
        assertEquals(0, player["selected_note", -1])
    }

    @Test
    fun `Delete bar deletes the selected note`() {
        val player = createPlayer()
        player.notes(2, selected = 0)

        player.interfaceOption("notes", "delete_bar", "Delete")

        assertEquals("note 1", player["note_0", ""])
        assertFalse(player.contains("note_1"))
    }

    @Test
    fun `Delete bar deletes all notes`() {
        val player = createPlayer()
        player.notes(3, selected = 1)

        player.interfaceOption("notes", "delete_bar", "Delete all")

        for (i in 0 until 3) {
            assertFalse(player.contains("note_$i"))
        }
        assertEquals(-1, player["selected_note", -1])
    }

    private fun Player.notes(count: Int, selected: Int) {
        for (i in 0 until count) {
            set("note_$i", "note $i")
        }
        set("selected_note", selected)
    }
}

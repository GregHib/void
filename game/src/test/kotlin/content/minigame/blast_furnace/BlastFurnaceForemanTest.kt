package content.minigame.blast_furnace

import WorldTest
import dialogueOption
import itemOnNpc
import npcOption
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class BlastFurnaceForemanTest : WorldTest() {

    @Test
    fun `Buy a hammer after the quest`() {
        val player = customer()
        player.inventory.add("coins", 1_500_000)

        player.buy()

        assertEquals(1, player.inventory.count("blast_fusion_hammer"))
        assertEquals(500_000, player.inventory.count("coins"))
    }

    @Test
    fun `A hammer can't be bought without enough coins`() {
        val player = customer()
        player.inventory.add("coins", 999_999)

        player.buy()

        assertFalse(player.inventory.contains("blast_fusion_hammer"))
        assertEquals(999_999, player.inventory.count("coins"))
    }

    @Test
    fun `A hammer can't be bought with a full inventory`() {
        val player = customer()
        player.inventory.add("coins", 1_500_000)
        player.inventory.add("bronze_dagger", 27)

        player.buy()

        assertFalse(player.inventory.contains("blast_fusion_hammer"))
        assertEquals(1_500_000, player.inventory.count("coins"))
    }

    @Test
    fun `Dragon metal isn't discussed before the quest`() {
        val player = createPlayer(emptyTile)
        player["while_guthix_sleeps"] = "unstarted"
        val foreman = createNPC("blast_furnace_foreman", emptyTile.addY(1))

        player.npcOption(foreman, "Talk-to")
        tick(2)
        player.skipDialogues()

        assertNull(player.dialogue)
    }

    @Test
    fun `Trade a hammer back in`() {
        val player = customer()
        player.inventory.add("blast_fusion_hammer")
        val foreman = createNPC("blast_furnace_foreman", emptyTile.addY(1))

        player.itemOnNpc(foreman, 0)
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertFalse(player.inventory.contains("blast_fusion_hammer"))
        assertEquals(1_000_000, player.inventory.count("coins"))
    }

    private fun customer(): Player {
        val player = createPlayer(emptyTile)
        player["while_guthix_sleeps"] = "completed"
        return player
    }

    private fun Player.buy() {
        val foreman = createNPC("blast_furnace_foreman", emptyTile.addY(1))
        npcOption(foreman, "Talk-to")
        tick(2)
        skipDialogues()
        dialogueOption(1)
        skipDialogues()
        dialogueOption(1)
        skipDialogues()
        dialogueOption(1)
        if (dialogue != null) {
            skipDialogues()
        }
    }
}

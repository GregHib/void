package content.area.kharidian_desert

import WorldTest
import dialogueContinue
import dialogueOption
import itemOnNpc
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class SimonTempletonTest : WorldTest() {

    private fun setup(met: Boolean = true): Pair<Player, NPC> {
        val player = createPlayer(Tile(3344, 2829))
        player["agility_pyramid_met_simon"] = met
        return player to createNPC("simon_templeton", Tile(3344, 2828))
    }

    private fun Player.talk(npc: NPC) {
        npcOption(npc, "Talk-to")
        tick(2)
        skipDialogues()
    }

    @Test
    fun `Introduce himself on first meeting`() {
        val (player, npc) = setup(met = false)
        player.inventory.add("pyramid_top")

        player.talk(npc)

        assertTrue(player["agility_pyramid_met_simon", false])
        assertEquals(1, player.inventory.count("pyramid_top"))
    }

    @Test
    fun `Sell pyramid tops`() {
        val (player, npc) = setup()
        player.inventory.add("pyramid_top", 3)

        player.talk(npc)
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("pyramid_top"))
        assertEquals(3000, player.inventory.count("coins"))
    }

    @Test
    fun `Keep pyramid tops`() {
        val (player, npc) = setup()
        player.inventory.add("pyramid_top")

        player.talk(npc)
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("pyramid_top"))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Sell all artefacts but the sceptre and notes`() {
        val (player, npc) = setup()
        player.inventory.add("pharaohs_sceptre_3")
        player.inventory.add("golden_statuette", 2)
        player.inventory.add("ivory_comb")
        player.inventory.add("stone_seal_noted", 5)

        player.talk(npc)
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(2550, player.inventory.count("coins"))
        assertEquals(1, player.inventory.count("pharaohs_sceptre_3"))
        assertEquals(5, player.inventory.count("stone_seal_noted"))
        assertEquals(0, player.inventory.count("golden_statuette"))
    }

    @Test
    fun `Sell one artefact`() {
        val (player, npc) = setup()
        player.inventory.add("golden_scarab", 2)

        player.itemOnNpc(npc, 0)
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1000, player.inventory.count("coins"))
        assertEquals(1, player.inventory.count("golden_scarab"))
    }

    @Test
    fun `Hand over pyramid top`() {
        val (player, npc) = setup()
        player.inventory.add("pyramid_top")

        player.itemOnNpc(npc, 0)
        tick(2)
        player.dialogueContinue()
        assertNotNull(player.dialogue)
        player.skipDialogues()

        assertEquals(1000, player.inventory.count("coins"))
    }

    @Test
    fun `Won't buy before meeting`() {
        val (player, npc) = setup(met = false)
        player.inventory.add("golden_scarab")

        player.itemOnNpc(npc, 0)
        tick(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("golden_scarab"))
    }
}

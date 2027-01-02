package content.area.kandarin.tree_gnome_stronghold

import WorldTest
import dialogueContinue
import dialogueOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.closeDialogue
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class BlurberryTest : WorldTest() {

    override var loadNpcs = true

    @Test
    fun `Complete cocktail training`() {
        val player = createPlayer(Tile(2481, 3490, 1))
        talk(player, "blurberry")
        player.dialogueOption("line2")
        player.skipDialogues()
        assertEquals("started", player["blurberry_training", ""])
        assertTrue(player.inventory.contains("cocktail_guide"))

        talk(player, "blurberry")
        assertEquals("fruit_blast", player["blurberry_training", ""])
        assertItems(player, "lemon" to 2, "orange" to 1, "pineapple" to 1, "cocktail_shaker" to 1, "cocktail_glass" to 1, "knife" to 1)

        for ((drink, next, items) in listOf(
            Triple("fruit_blast", "pineapple_punch", arrayOf("pineapple" to 3, "orange" to 2, "lemon" to 1, "lime" to 1)),
            Triple("pineapple_punch", "wizard_blizzard", arrayOf("vodka" to 2, "gin" to 1, "lemon" to 1, "pineapple" to 1, "lime" to 2, "orange" to 1)),
            Triple("wizard_blizzard", "short_green_guy", arrayOf("vodka" to 1, "lime" to 4, "equa_leaves" to 1)),
            Triple("short_green_guy", "completed", emptyArray()),
        )) {
            player.inventory.clear()
            player.inventory.add("cocktail_shaker")
            player.inventory.add("premade_$drink")
            talk(player, "blurberry")
            assertEquals(drink, player["blurberry_training", ""])

            player.inventory.clear()
            player.inventory.add(drink)
            talk(player, "blurberry")
            assertEquals(next, player["blurberry_training", ""])
            assertEquals(0, player.inventory.count(drink))
            assertItems(player, *items)
        }
        player.inventory.clear()
        talk(player, "blurberry")
        assertEquals("completed", player["blurberry_training", ""])
        assertTrue(player.inventory.isEmpty())
    }

    @Test
    fun `Leaving early doesn't lose the next ingredients`() {
        val player = createPlayer(Tile(2481, 3490, 1))
        player["blurberry_training"] = "fruit_blast"
        player.inventory.add("fruit_blast")
        player.npcOption(NPCs.find(player.tile.regionLevel, "blurberry"), "Talk-to")
        tickIf { player.dialogue == null }
        player.dialogueContinue(2)
        assertEquals("pineapple_punch", player["blurberry_training", ""])
        player.closeDialogue()
        tick(2)
        assertItems(player, "pineapple" to 3, "orange" to 2, "lemon" to 1, "lime" to 1)
    }

    @Test
    fun `Replace a lost cocktail shaker`() {
        val player = createPlayer(Tile(2481, 3490, 1))
        player["blurberry_training"] = "wizard_blizzard"
        talk(player, "blurberry")
        player.dialogueOption("line1")
        player.skipDialogues()
        assertEquals(1, player.inventory.count("cocktail_shaker"))
    }

    @Test
    fun `Buy an ingredient from the barman`() {
        val player = createPlayer(Tile(2480, 3488, 1))
        player.inventory.add("coins", 30)
        talk(player, "barman_tree_gnome_stronghold")
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        player.dialogueOption("line3")
        player.skipDialogues()
        assertEquals(1, player.inventory.count("cocktail_shaker"))
        assertEquals(10, player.inventory.count("coins"))

        talk(player, "barman_tree_gnome_stronghold")
        player.dialogueOption("line2")
        player.dialogueContinue(2)
        player.dialogueOption("line1")
        player.skipDialogues()
        assertEquals(0, player.inventory.count("lemon"))
        assertEquals(10, player.inventory.count("coins"))
    }

    private fun assertItems(player: Player, vararg items: Pair<String, Int>) {
        for ((item, amount) in items) {
            assertEquals(amount, player.inventory.count(item), item)
        }
    }

    private fun talk(player: Player, id: String) {
        player.npcOption(NPCs.find(player.tile.regionLevel, id), "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        tick()
    }
}

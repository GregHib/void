package content.area.fremennik_province.keldagrim

import WorldTest
import content.entity.player.bank.bank
import dialogueOption
import npcOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class HirkoTest : WorldTest() {

    @TestFactory
    fun `Buy a bolt pouch`() = listOf(
        Triple(2000, 0, true),
        Triple(1500, 27, true),
        Triple(2000, 27, false),
        Triple(1499, 0, false),
    ).map { (coins, junk, sold) ->
        dynamicTest("$coins coins and $junk other items") {
            val player = createPlayer(emptyTile)
            player.inventory.add("coins", coins)
            if (junk > 0) {
                player.inventory.add("bronze_dagger", junk)
            }

            player.askAboutAmmo()
            player.dialogueOption(1)
            player.skipDialogues()

            assertEquals(sold, player.inventory.contains("bolt_pouch"))
            assertEquals(if (sold) coins - 1500 else coins, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Only one pouch can be owned`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("coins", 1500)
        player.bank.add("bolt_pouch")

        player.askAboutAmmo()

        assertNull(player.dialogue)
        assertFalse(player.inventory.contains("bolt_pouch"))
    }

    private fun Player.askAboutAmmo() {
        val hirko = createNPC("hirko", emptyTile.addY(1))
        npcOption(hirko, "Talk-to")
        tick(2)
        skipDialogues()
        dialogueOption(2)
        skipDialogues()
    }
}

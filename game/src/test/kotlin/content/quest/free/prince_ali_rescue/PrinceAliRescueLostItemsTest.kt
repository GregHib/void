package content.quest.free.prince_ali_rescue

import WorldTest
import content.entity.player.bank.bank
import dialogueOption
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import npcOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrinceAliRescueLostItemsTest : WorldTest() {

    private val stagesBeforeRescue = listOf("leela", "guard", "joe_beer", "joe_beers", "keli_tied_up")

    @TestFactory
    fun `Ned makes a wig until the prince is free`() = stagesBeforeRescue.map { stage ->
        dynamicTest(stage) {
            val player = createPlayer(emptyTile)
            player["prince_ali_rescue"] = stage
            player.inventory.add("ball_of_wool", 3)

            player.talkTo("ned")
            player.dialogueOption("line1") // Other things
            player.skipDialogues()
            player.dialogueOption("line2") // Wig
            player.skipDialogues()
            player.dialogueOption("line1") // I have them here
            player.skipDialogues()

            assertTrue(player.inventory.contains("wig_grey"))
        }
    }

    @TestFactory
    fun `Aggie makes skin paste until the prince is free`() = stagesBeforeRescue.map { stage ->
        dynamicTest(stage) {
            val player = createPlayer(emptyTile)
            player["prince_ali_rescue"] = stage
            player.inventory.add("ashes", "pot_of_flour", "bucket_of_water", "redberries")

            player.talkTo("aggie")
            player.dialogueOption("line2") // Prince Ali Rescue
            player.skipDialogues()
            player.dialogueOption("line1") // Yes please
            player.skipDialogues()

            assertTrue(player.inventory.contains("paste"))
        }
    }

    @Test
    fun `Leela replaces a lost key for 15 coins after Keli is tied up`() {
        val player = createPlayer(emptyTile)
        player["prince_ali_rescue"] = "keli_tied_up"
        player.inventory.add("coins", 20)

        player.talkTo("leela")

        assertNull(player.dialogue)
        assertEquals(1, player.inventory.count("bronze_key_prince_ali_rescue"))
        assertEquals(5, player.inventory.count("coins"))
    }

    @Test
    fun `Leela doesn't replace a lost key without enough coins`() {
        val player = createPlayer(emptyTile)
        player["prince_ali_rescue"] = "keli_tied_up"
        player.inventory.add("coins", 14)

        player.talkTo("leela")

        assertEquals(0, player.inventory.count("bronze_key_prince_ali_rescue"))
        assertEquals(14, player.inventory.count("coins"))
    }

    @Test
    fun `Leela doesn't sell a second key`() {
        val player = createPlayer(emptyTile)
        player["prince_ali_rescue"] = "keli_tied_up"
        player.inventory.add("coins", 15)
        player.bank.add("bronze_key_prince_ali_rescue")

        player.talkTo("leela")

        assertEquals(0, player.inventory.count("bronze_key_prince_ali_rescue"))
        assertEquals(15, player.inventory.count("coins"))
    }

    @TestFactory
    fun `Skin paste is recognised when listing what is missing`() = listOf(
        "osman_normal" to "guard",
        "leela" to "leela",
    ).map { (npc, stage) ->
        dynamicTest(npc) {
            val (player, client) = createClient(npc, emptyTile)
            player["prince_ali_rescue"] = stage
            player.inventory.add("paste")
            mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
            try {
                player.talkTo(npc)
                if (npc == "leela") {
                    player.dialogueOption("line1") // I must make a disguise
                    player.skipDialogues()
                }

                verify { client.interfaceText(any(), match { it.startsWith("You have the skin paint") }) }
            } finally {
                unmockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
            }
        }
    }

    private fun Player.talkTo(id: String) {
        npcOption(createNPC(id, emptyTile.addY(1)), "Talk-to")
        tick()
        skipDialogues()
    }
}

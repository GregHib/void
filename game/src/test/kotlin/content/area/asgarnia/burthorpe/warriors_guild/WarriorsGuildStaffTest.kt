package content.area.asgarnia.burthorpe.warriors_guild

import WorldTest
import dialogueOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class WarriorsGuildStaffTest : WorldTest() {

    private fun talkTo(id: String, option: String = "Talk-to"): Player {
        val player = createPlayer(emptyTile, "wg-$id-$option")
        val npc = createNPC(id, emptyTile.addY(1))
        player.npcOption(npc, option)
        tick(2)
        return player
    }

    private fun Player.pick(vararg options: Int) {
        for (option in options) {
            skipDialogues()
            dialogueOption(option)
        }
        if (dialogue != null) {
            skipDialogues()
        }
    }

    @TestFactory
    fun `Shopkeepers open their shop`() = listOf(
        "lilly" to "warrior_guild_potion_shop",
        "lidio" to "warriors_guild_food_shop",
        "anton" to "warriors_guild_armoury",
    ).flatMap { (npc, shop) ->
        listOf("Talk-to", "Trade").map { option ->
            dynamicTest("$option $npc") {
                val player = talkTo(npc, option)
                if (option == "Talk-to") {
                    player.skipDialogues()
                }
                if (npc == "lilly" && option == "Talk-to") {
                    player.dialogueOption(1)
                }
                assertTrue(player.hasOpen("shop"))
                assertEquals(shop, player["shop", ""])
            }
        }
    }

    @Test
    fun `Jade opens the bank`() {
        val player = talkTo("jade", "Bank")
        assertTrue(player.hasOpen("bank"))
    }

    @Test
    fun `Jade only tells her story once`() {
        val player = talkTo("jade")
        player.pick(5)
        assertEquals("dialogue_multi4", player.dialogue)
    }

    @TestFactory
    fun `Every branch of the conversations can be followed to goodbye`() = listOf(
        // All five topics are offered until one has been picked, tokens starts over
        "harrallak_menarous_2" to intArrayOf(1, 1, 1, 2, 3, 4, 4, 1, 5),
        "shanomi" to intArrayOf(1, 2, 3),
        "jimmy" to intArrayOf(1, 2, 3, 4),
        "kamfreena" to intArrayOf(1, 2, 1, 2, 3, 4),
        "ref" to intArrayOf(1),
        "gamfred" to intArrayOf(2, 2, 2),
        "lilly" to intArrayOf(3),
    ).map { (npc, options) ->
        dynamicTest(npc) {
            val player = talkTo(npc)
            player.pick(*options)
            assertNull(player.dialogue)
        }
    }

    @Test
    fun `Sloane sells a skillcape to masters of strength`() {
        val player = createPlayer(emptyTile, "wg-sloane")
        player.experience.set(Skill.Strength, 14_000_000.0)
        player.inventory.add("coins", 99_000)
        val sloane = createNPC("sloane", emptyTile.addY(1))

        player.npcOption(sloane, 0)
        tick(2)
        player.pick(2, 3, 1, 2)

        assertEquals(1, player.inventory.count("strength_cape"))
        assertEquals(0, player.inventory.count("coins"))
    }
}

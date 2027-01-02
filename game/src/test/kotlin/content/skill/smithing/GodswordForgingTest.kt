package content.skill.smithing

import WorldTest
import containsMessage
import dialogueOption
import itemOnItem
import itemOnObject
import itemOption
import messages
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class GodswordForgingTest : WorldTest() {

    private val gods = listOf("armadyl", "bandos", "saradomin", "zamorak")

    @TestFactory
    fun `Join two pieces of the godsword`() = listOf(
        Triple("godsword_shard_1", "godsword_shard_2", "godsword_shards_1_and_2"),
        Triple("godsword_shard_3", "godsword_shard_1", "godsword_shards_1_and_3"),
        Triple("godsword_shard_3", "godsword_shard_2", "godsword_shards_2_and_3"),
        Triple("godsword_shard_3", "godsword_shards_1_and_2", "godsword_blade"),
        Triple("godsword_shards_1_and_3", "godsword_shard_2", "godsword_blade"),
        Triple("godsword_shard_1", "godsword_shards_2_and_3", "godsword_blade"),
    ).map { (first, second, result) ->
        dynamicTest("$first and $second make $result") {
            val player = smith(first, second, "hammer")
            val experience = player.experience.get(Skill.Smithing)

            player.forge(first)

            assertEquals(1, player.inventory.count(result))
            assertFalse(player.inventory.contains(first))
            assertFalse(player.inventory.contains(second))
            assertTrue(player.inventory.contains("hammer"))
            assertEquals(experience + 100.0, player.experience.get(Skill.Smithing))
        }
    }

    @Test
    fun `Three loose shards make a blade in two steps`() {
        val player = smith("godsword_shard_1", "godsword_shard_2", "godsword_shard_3", "hammer")
        val experience = player.experience.get(Skill.Smithing)

        player.forge("godsword_shard_1")
        player.forge("godsword_shard_3")

        assertEquals(1, player.inventory.count("godsword_blade"))
        assertEquals(26, player.inventory.spaces)
        assertEquals(experience + 200.0, player.experience.get(Skill.Smithing))
    }

    @TestFactory
    fun `Pieces are kept when they can't be joined`() = listOf(
        "level" to { smith("godsword_shard_1", "godsword_shard_2", "hammer", level = 79) },
        "hammer" to { smith("godsword_shard_1", "godsword_shard_2") },
        "blast fusion hammer" to { smith("godsword_shard_1", "godsword_shard_2", "blast_fusion_hammer") },
        "same shard" to { smith("godsword_shard_1", "godsword_shard_1", "hammer") },
        "overlapping shards" to { smith("godsword_shard_1", "godsword_shards_1_and_2", "hammer") },
    ).map { (name, setup) ->
        dynamicTest(name) {
            val player = setup()
            val items = player.inventory.items.toList()
            val experience = player.experience.get(Skill.Smithing)

            player.forge("godsword_shard_1")

            assertEquals(items, player.inventory.items.toList())
            assertEquals(experience, player.experience.get(Skill.Smithing))
        }
    }

    @Test
    fun `Pieces and hilts can't be joined without an anvil`() {
        val player = smith("godsword_shard_1", "godsword_shard_2", "bandos_hilt")

        player.itemOnItem("godsword_shard_1", "godsword_shard_2")
        tick(2)
        assertEquals(1, player.messages.count { it.contains("try forging them") })

        player.itemOnItem("bandos_hilt", "godsword_shard_2")
        tick(2)
        assertEquals(1, player.messages.count { it.contains("completely reforged blade") })
    }

    @TestFactory
    fun `Attach and detach a hilt`() = gods.map { god ->
        dynamicTest(god) {
            val player = createPlayer(emptyTile)
            player.inventory.add("${god}_hilt", "godsword_blade")

            player.itemOnItem("${god}_hilt", "godsword_blade")
            tick(3)

            assertTrue(player.inventory.contains("${god}_godsword"))
            assertEquals(27, player.inventory.spaces)

            player.itemOption("Dismantle", "${god}_godsword")
            tick()
            player.dialogueOption(1)
            tick()

            assertTrue(player.inventory.contains("${god}_hilt"))
            assertTrue(player.inventory.contains("godsword_blade"))
            assertEquals(26, player.inventory.spaces)
        }
    }

    @Test
    fun `Dismantling can be declined`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bandos_godsword")

        player.itemOption("Dismantle", "bandos_godsword")
        tick()
        player.dialogueOption(2)
        tick()

        assertTrue(player.inventory.contains("bandos_godsword"))
    }

    @Test
    fun `Dismantling needs a free slot`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("bandos_godsword")
        player.inventory.add("bronze_dagger", 27)

        player.itemOption("Dismantle", "bandos_godsword")
        tick()
        player.dialogueOption(1)
        tick()

        assertTrue(player.inventory.contains("bandos_godsword"))
        assertFalse(player.inventory.contains("bandos_hilt"))
        assertTrue(player.containsMessage("inventory"))
    }

    private fun smith(vararg items: String, level: Int = 80): Player {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, level)
        for (item in items) {
            player.inventory.add(item)
        }
        return player
    }

    private fun Player.forge(piece: String) {
        val anvil = createObject("anvil", emptyTile.addY(1))
        itemOnObject(anvil, inventory.indexOf(piece))
        tick(2)
        skipDialogues()
        tick(6)
        if (dialogue != null) {
            skipDialogues()
        }
    }
}

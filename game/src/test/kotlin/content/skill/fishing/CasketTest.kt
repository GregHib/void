package content.skill.fishing

import WorldTest
import equipItem
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CasketTest : WorldTest() {

    @Test
    fun `Opening a casket rewards a little treasure`() {
        val player = createPlayer(Tile(3221, 3218), "casket_open")
        player.inventory.add("casket")

        player.equipItem("casket", option = "Open")
        tick(2)

        assertFalse(player.inventory.contains("casket"))
        assertFalse(player.inventory.isEmpty(), "Expected treasure inside the casket")
        assertTrue(player["messages", emptyList<String>()].any { it.startsWith("You open the casket and find") })
    }

    @Test
    fun `Casket isn't empty for players already on a trail`() {
        var first = true
        setRandom(object : Random() {
            override fun nextBits(bitCount: Int) = 0

            // Land on the clue first
            override fun nextInt(from: Int, until: Int) = if (first) from.also { first = false } else until - 1
        })
        val player = createPlayer(Tile(3221, 3218), "casket_trail")
        player.inventory.add("clue_scroll_easy")
        player.inventory.add("casket")
        first = true

        player.equipItem("casket", option = "Open")
        tick(2)

        assertFalse(first)
        assertFalse(player.inventory.contains("casket"))
        assertTrue(player.inventory.contains("coins"))
    }
}

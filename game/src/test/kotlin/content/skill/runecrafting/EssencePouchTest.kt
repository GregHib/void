package content.skill.runecrafting

import WorldTest
import itemOnItem
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertFalse

internal class EssencePouchTest : WorldTest() {

    @Test
    fun `Fill essence with empty pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player.inventory.add("rune_essence", 2)
        player.inventory.add("pure_essence", 2)

        player.itemOption("Fill", "small_pouch")

        assertEquals(2, player.inventory.count("rune_essence"))
        assertEquals(0, player.inventory.count("pure_essence"))
        assertEquals(2, player["small_pouch_essence", 0])
        assertTrue(player["small_pouch_pure", false])
    }

    @Test
    fun `Fill essence with partially filled pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player["small_pouch_essence"] = 1
        player["small_pouch_pure"] = true
        player.inventory.add("rune_essence")
        player.inventory.add("pure_essence")

        player.itemOption("Fill", "small_pouch")

        assertEquals(1, player.inventory.count("rune_essence"))
        assertEquals(0, player.inventory.count("pure_essence"))
        assertEquals(2, player["small_pouch_essence", 0])
        assertTrue(player["small_pouch_pure", false])
    }

    @Test
    fun `Fill essence with almost full pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player["small_pouch_essence"] = 2
        player.inventory.add("rune_essence", 2)

        player.itemOption("Fill", "small_pouch")

        assertEquals(1, player.inventory.count("rune_essence"))
        assertEquals(3, player["small_pouch_essence", 0])
    }

    @Test
    fun `Fill essence with full pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player["small_pouch_essence"] = 3
        player.inventory.add("rune_essence", 2)

        player.itemOption("Fill", "small_pouch")

        assertEquals(2, player.inventory.count("rune_essence"))
        assertEquals(3, player["small_pouch_essence", 0])
    }

    @Test
    fun `Empty essence from empty pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 10)

        player.itemOption("Empty", "medium_pouch")

        assertEquals(10, player.inventory.charges(player, 0))
        assertEquals(0, player.inventory.count("pure_essence"))
        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(0, player["small_pouch_essence", 0])
    }

    @Test
    fun `Empty essence from partially filled pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 10)
        player["medium_pouch_essence"] = 5

        player.itemOption("Empty", "medium_pouch")

        assertEquals(10, player.inventory.charges(player, 0))
        assertEquals(5, player.inventory.count("rune_essence"))
        assertEquals(0, player["small_pouch_essence", 0])
    }

    @Test
    fun `Empty essence from full pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "large_pouch", 10)
        player["large_pouch_essence"] = 9
        player["large_pouch_pure"] = true

        player.itemOption("Empty", "large_pouch")

        assertEquals(10, player.inventory.charges(player, 0))
        assertEquals(9, player.inventory.count("pure_essence"))
        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(0, player["large_pouch_essence", 0])
    }

    @Test
    fun `Empty essence from full pouch into almost full inventory`() {
        val player = createPlayer()
        player.inventory.set(0, "giant_pouch", 10)
        player["giant_pouch_essence"] = 12
        player["giant_pouch_pure"] = true
        player.inventory.add("shark", 22)

        player.itemOption("Empty", "giant_pouch")

        assertEquals(10, player.inventory.charges(player, 0))
        assertEquals(5, player.inventory.count("pure_essence"))
        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(7, player["giant_pouch_essence", 0])
    }

    @Test
    fun `Fill essence damages pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 1)
        player.inventory.add("rune_essence", 6)

        player.itemOption("Fill", "medium_pouch")

        assertFalse(player.inventory.contains("medium_pouch"))
        assertTrue(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(20, player.inventory.charges(player, 0))
        assertEquals(0, player.inventory.count("pure_essence"))
        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(6, player["medium_pouch_essence", 0])
    }

    @Test
    fun `New medium pouch does not degrade on first fill`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 45)
        player.inventory.add("rune_essence", 6)

        player.itemOption("Fill", "medium_pouch")

        assertTrue(player.inventory.contains("medium_pouch"))
        assertFalse(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(44, player.inventory.charges(player, 0))
        assertEquals(6, player["medium_pouch_essence", 0])
    }

    @Test
    fun `Medium pouch degrades on its forty fifth fill`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 45)
        player.inventory.add("rune_essence")

        repeat(44) {
            player.itemOption("Fill", "medium_pouch")
            player.itemOption("Empty", "medium_pouch")
        }

        assertTrue(player.inventory.contains("medium_pouch"))
        assertEquals(1, player.inventory.charges(player, 0))

        player.itemOption("Fill", "medium_pouch")

        assertFalse(player.inventory.contains("medium_pouch"))
        assertTrue(player.inventory.contains("medium_pouch_damaged"))
    }

    @Test
    fun `Adding essence damages pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 1)
        player.inventory.add("rune_essence")

        player.itemOnItem(1, 0)
        tick(1)

        assertFalse(player.inventory.contains("medium_pouch"))
        assertTrue(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(20, player.inventory.charges(player, 0))
        assertEquals(1, player["medium_pouch_essence", 0])
    }

    @Test
    fun `Empty essence does not damage pouch`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 1)
        player["medium_pouch_essence"] = 6

        player.itemOption("Empty", "medium_pouch")

        assertTrue(player.inventory.contains("medium_pouch"))
        assertFalse(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(1, player.inventory.charges(player, 0))
        assertEquals(6, player.inventory.count("rune_essence"))
        assertEquals(0, player["medium_pouch_essence", 0])
    }

    @Test
    fun `Emptying pure pouch allows rune essence to be added`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 10)
        player["medium_pouch_essence"] = 1
        player["medium_pouch_pure"] = true
        player.inventory.add("rune_essence")

        player.itemOption("Empty", "medium_pouch")
        player.itemOnItem(1, 0)
        tick(1)

        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(1, player["medium_pouch_essence", 0])
        assertFalse(player["medium_pouch_pure", false])
    }

    @Test
    fun `Destroying pouch clears stored contents`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch_damaged", 1)
        player.inventory.add("rune_essence")

        player.itemOption("Fill", "medium_pouch_damaged")

        assertFalse(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(0, player["medium_pouch_essence", 0])
        assertFalse(player["medium_pouch_pure", false])
    }

    @Test
    fun `Add essence to empty pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player.inventory.add("rune_essence", 2)
        player.inventory.add("pure_essence", 2)

        player.itemOnItem(1, 0)
        tick(1)

        assertEquals(1, player.inventory.count("rune_essence"))
        assertEquals(2, player.inventory.count("pure_essence"))
        assertEquals(1, player["small_pouch_essence", 0])
        assertFalse(player["small_pouch_pure", false])
    }

    @Test
    fun `Can't add pure essence to partially filled rune essence pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player["small_pouch_pure"] = false
        player["small_pouch_essence"] = 2
        player.inventory.add("rune_essence", 2)
        player.inventory.add("pure_essence", 2)

        player.itemOnItem(3, 0)
        tick(1)

        assertEquals(2, player.inventory.count("rune_essence"))
        assertEquals(2, player.inventory.count("pure_essence"))
        assertEquals(2, player["small_pouch_essence", 0])
        assertFalse(player["small_pouch_pure", false])
    }

    @Test
    fun `Can't add rune essence to partially filled pure essence pouch`() {
        val player = createPlayer()
        player.inventory.add("small_pouch")
        player["small_pouch_pure"] = true
        player["small_pouch_essence"] = 2
        player.inventory.add("rune_essence", 2)
        player.inventory.add("pure_essence", 2)

        player.itemOnItem(1, 0)
        tick(1)

        assertEquals(2, player.inventory.count("rune_essence"))
        assertEquals(2, player.inventory.count("pure_essence"))
        assertEquals(2, player["small_pouch_essence", 0])
        assertTrue(player["small_pouch_pure", false])
    }

    @Test
    fun `Dropping a pouch removes the essence inside`() {
        val player = createPlayer()
        player.inventory.set(0, "medium_pouch", 10)
        player["medium_pouch_essence"] = 2
        player["medium_pouch_pure"] = true

        player.itemOption("Drop", "medium_pouch")

        assertFalse(player.inventory.contains("medium_pouch"))
        assertEquals(0, player.inventory.count("pure_essence"))
        assertEquals(0, player.inventory.count("rune_essence"))
        assertEquals(0, player["medium_pouch_essence", 0])
        assertFalse(player["medium_pouch_pure", false])
    }
}

package content.area.wilderness.abyss

import WorldTest
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class DarkMageTest : WorldTest() {

    @Test
    fun `Repaired pouches have the full pouch charges`() {
        val player = createPlayer(Tile(3039, 4833))
        val mage = createNPC("dark_mage", Tile(3039, 4834))
        player.inventory.set(0, "medium_pouch_damaged", 3)
        player.inventory.set(1, "large_pouch_damaged", 5)
        player.inventory.set(2, "giant_pouch_damaged", 7)

        player.npcOption(mage, "Repair-pouches")
        tick(5)

        assertTrue(player.inventory.contains("medium_pouch"))
        assertTrue(player.inventory.contains("large_pouch"))
        assertTrue(player.inventory.contains("giant_pouch"))
        assertFalse(player.inventory.contains("medium_pouch_damaged"))
        assertEquals(45, player.inventory.charges(player, 0))
        assertEquals(29, player.inventory.charges(player, 1))
        assertEquals(10, player.inventory.charges(player, 2))
    }
}

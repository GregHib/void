package content.entity.player.kept

import WorldTest
import content.social.trade.offer
import interfaceOption
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import walk
import world.gregs.voidps.engine.client.variable.PlayerVariables
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.login.protocol.encode.sendVarc

internal class PriceCheckerTest : WorldTest() {

    @Test
    fun `Check price of item`() {
        val player = createPlayer()
        player.inventory.add("bronze_sword")

        player.interfaceOption("worn_equipment", "price", "Show Price-checker")
        player.interfaceOption("price_checker_side", "items", "Add", 0, Item("bronze_sword"), slot = 0)

        assertTrue(player.inventory[0].isEmpty())
        assertEquals(Item("bronze_sword"), player.offer[0])
    }

    @Test
    fun `Empty price checker sends a total of zero`() {
        val player = createPlayer()
        val client: Client = mockk(relaxed = true)
        (player.variables as PlayerVariables).client = client
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        try {
            player.interfaceOption("worn_equipment", "price", "Show Price-checker")

            verify(atLeast = 1) { client.sendVarc(728, 0) }
        } finally {
            unmockkStatic("world.gregs.voidps.network.login.protocol.encode.VarcEncoderKt")
        }
    }

    @Test
    fun `Remove checked item`() {
        val player = createPlayer()
        player.inventory.add("bronze_sword")

        player.interfaceOption("worn_equipment", "price", "Show Price-checker")
        player.interfaceOption("price_checker_side", "items", "Add", 0, Item("bronze_sword"), slot = 0)
        player.interfaceOption("price_checker", "items", "Remove-1", 0, Item("bronze_sword"), slot = 0)

        assertEquals(Item("bronze_sword"), player.inventory[0])
        assertTrue(player.offer[0].isEmpty())
    }

    @Test
    fun `Return checked items on interface close`() {
        val player = createPlayer()
        player.inventory.add("bronze_sword")

        player.interfaceOption("worn_equipment", "price", "Show Price-checker")
        player.interfaceOption("price_checker_side", "items", "Add", 0, Item("bronze_sword"), slot = 0)
        player.walk(player.tile.addX(1))
        tick()

        assertEquals(Item("bronze_sword"), player.inventory[0])
        assertTrue(player.offer.isEmpty())
    }
}

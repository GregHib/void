package content.entity.npc.shop.general

import WorldTest
import content.entity.npc.shop.openShop
import content.entity.npc.shop.shopInventory
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class GeneralStoreTest : WorldTest() {

    @BeforeEach
    fun restock() {
        GeneralStores.stores.clear()
    }

    // https://runescape.wiki/w/Lumbridge_General_Store?oldid=3945668
    @TestFactory
    fun `Sell to a general store`() = mapOf("bowl" to 1, "cake_tin" to 4, "chisel" to 5, "hammer" to 5, "bucket" to 0).map { (item, price) ->
        dynamicTest(item) {
            val player = customer()
            player.inventory.add(item)

            sell(player, item)

            assertEquals(0, player.inventory.count(item))
            assertEquals(price, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Buying stock out raises the price`() {
        val player = customer()
        player.inventory.add("coins", 1000)

        buy(player, "chisel", 10)

        // 14 coins for the first, 17 for the last
        assertEquals(10, player.inventory.count("chisel"))
        assertEquals(1000 - 154, player.inventory.count("coins"))
        assertEquals(0, player.shopInventory(false).count("chisel"))
    }

    @Test
    fun `Buy sold items back for their full value`() {
        val player = customer()
        player.inventory.add("iron_battleaxe", 2)
        sell(player, "iron_battleaxe")
        assertEquals(72, player.inventory.count("coins"))
        assertEquals(1, player.shopInventory(false).count("iron_battleaxe"))
        player.inventory.add("coins", 1000)

        buy(player, "iron_battleaxe", 1)

        assertEquals(1072 - 182, player.inventory.count("coins"))
        assertEquals(2, player.inventory.count("iron_battleaxe"))
    }

    @Test
    fun `Noted items are sold unnoted`() {
        val player = customer()
        player.inventory.add("iron_battleaxe_noted", 5)

        player.interfaceOption("shop_side", "inventory", "Sell 5", item = Item("iron_battleaxe_noted"), slot = 0)

        assertEquals(5, player.shopInventory(false).count("iron_battleaxe"))
        assertEquals(72 * 5, player.inventory.count("coins"))
    }

    @Test
    fun `Untradeable items can't be sold`() {
        val player = customer()
        player.inventory.add("fire_cape")

        sell(player, "fire_cape")

        assertEquals(1, player.inventory.count("fire_cape"))
        assertEquals(0, player.inventory.count("coins"))
    }

    private fun customer(): Player {
        val player = createPlayer(emptyTile)
        player.openShop("lumbridge_general_store")
        return player
    }

    private fun sell(player: Player, item: String) {
        player.interfaceOption("shop_side", "inventory", "Sell 1", item = Item(item), slot = player.inventory.indexOf(item))
    }

    private fun buy(player: Player, item: String, amount: Int) {
        player.interfaceOption("shop", "stock", "Buy-$amount", slot = player.shopInventory(false).indexOf(item) * 6)
    }
}

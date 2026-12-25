package content.minigame.castle_wars

import WorldTest
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class CastleWarsShopTest : WorldTest() {

    @Test
    fun `Every reward has a button, a price and a purchase message`() {
        val rows = Tables.get("castle_wars_rewards").rows()

        assertEquals(42, rows.size)
        for (row in rows) {
            val item = row.itemList("items").first()
            // The manual is the only free reward
            assertEquals(row.rowId == "castle_wars_manual", EnumDefinitions.int("castle_wars_ticket_prices", item) == 0, row.rowId)
            assertTrue(EnumDefinitions.string("castle_wars_purchase_messages", item).isNotEmpty(), row.rowId)
            assertTrue(InterfaceDefinitions.getComponent("castle_wars_shop", row.rowId) != null, row.rowId)
        }
    }

    @Test
    fun `Buying a reward exchanges tickets for the item`() {
        val player = shopper(tickets = 10)

        player.buy("basic_decorative_platebody")

        assertEquals(2, player.inventory.count("castle_wars_ticket_gold"))
        assertEquals(1, player.inventory.count("basic_decorative_platebody"))
    }

    @Test
    fun `Can't buy a reward without enough tickets`() {
        val player = shopper(tickets = 7)

        player.buy("basic_decorative_platebody")

        assertEquals(7, player.inventory.count("castle_wars_ticket_gold"))
        assertEquals(0, player.inventory.count("basic_decorative_platebody"))
    }

    @Test
    fun `Potion sets give every potion in the set`() {
        val player = shopper(tickets = 1)

        player.buy("melee_potion_set")

        assertEquals(0, player.inventory.count("castle_wars_ticket_gold"))
        for (type in listOf("attack", "strength", "defence", "energy")) {
            assertEquals(1, player.inventory.count("cw_super_${type}_potion_4"))
        }
    }

    @Test
    fun `Potion sets aren't sold without space for every potion`() {
        val player = shopper(tickets = 2)
        player.inventory.add("bronze_sword", 25)

        player.buy("melee_potion_set")

        assertEquals(2, player.inventory.count("castle_wars_ticket_gold"))
        assertEquals(0, player.inventory.count("cw_super_attack_potion_4"))
    }

    @Test
    fun `Ballista ammo is topped up to one hundred`() {
        val player = shopper(tickets = 10)
        player.inventory.add("ballista_ammo", 30)

        player.buy("ballista_ammo")
        player.buy("ballista_ammo")

        assertEquals(6, player.inventory.count("castle_wars_ticket_gold"))
        assertEquals(100, player.inventory.count("ballista_ammo"))
    }

    @Test
    fun `The manual is free`() {
        val player = shopper(tickets = 0)

        player.buy("castle_wars_manual")

        assertEquals(1, player.inventory.count("castle_wars_manual"))
    }

    @Test
    fun `Capes can only be bought once unlocked`() {
        val player = shopper(tickets = 1000)

        player.buy("castle_wars_kills_cape")
        assertEquals(0, player.inventory.count("castle_wars_kills_cape"))

        player["castle_wars_kills_cape_unlocked"] = true
        player.buy("castle_wars_kills_cape")
        assertEquals(1, player.inventory.count("castle_wars_kills_cape"))
    }

    private fun shopper(tickets: Int): Player {
        val player = createPlayer()
        if (tickets > 0) {
            player.inventory.add("castle_wars_ticket_gold", tickets)
        }
        player.open("castle_wars_shop")
        return player
    }

    private fun Player.buy(reward: String) {
        interfaceOption("castle_wars_shop", reward, "Buy")
        tick()
    }
}

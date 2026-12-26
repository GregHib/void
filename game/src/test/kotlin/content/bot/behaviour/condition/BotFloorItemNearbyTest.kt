package content.bot.behaviour.condition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.ItemDefinition
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems

class BotFloorItemNearbyTest {

    private lateinit var player: Player

    @BeforeEach
    fun setup() {
        FloorItems.clear()
        ItemDefinitions.clear()
        ItemDefinitions.set(
            arrayOf(ItemDefinition(), ItemDefinition()),
            mapOf("bandage" to 0, "coins" to 1),
        )
        player = Player()
    }

    private fun drop(id: String, dx: Int = 0) {
        FloorItems.add(player.tile.addX(dx), id, 1, owner = player.accountName)
        FloorItems.run()
    }

    @Test
    fun `Parse defaults to at least one`() {
        val condition = Condition.parse(listOf("floor_item_nearby" to listOf(mapOf("id" to "bandage"))), "test").single()

        assertEquals(BotFloorItemNearby("bandage", 10, min = 1), condition)
    }

    @Test
    fun `Parse radius and max`() {
        val condition = Condition.parse(listOf("floor_item_nearby" to listOf(mapOf("id" to "bandage", "radius" to 4, "max" to 0))), "test").single()

        assertEquals(BotFloorItemNearby("bandage", 4, max = 0), condition)
    }

    @Test
    fun `Matches item within radius`() {
        drop("bandage", 2)

        assertTrue(BotFloorItemNearby("bandage", 3, min = 1).check(player))
    }

    @Test
    fun `Ignores item outside radius`() {
        drop("bandage", 6)

        assertFalse(BotFloorItemNearby("bandage", 3, min = 1).check(player))
    }

    @Test
    fun `Ignores item with different id`() {
        drop("coins")

        assertFalse(BotFloorItemNearby("bandage", 3, min = 1).check(player))
    }

    @Test
    fun `Ignores item only someone else can see`() {
        FloorItems.add(player.tile, "bandage", 1, owner = "someone_else")
        FloorItems.run()

        assertFalse(BotFloorItemNearby("bandage", 3, min = 1).check(player))
    }

    @Test
    fun `Wildcard id matches`() {
        drop("bandage")

        assertTrue(BotFloorItemNearby("band*", 3, min = 1).check(player))
    }

    @Test
    fun `Max zero passes when none nearby and fails when one nearby`() {
        assertTrue(BotFloorItemNearby("bandage", 3, max = 0).check(player))

        drop("bandage")

        assertFalse(BotFloorItemNearby("bandage", 3, max = 0).check(player))
    }

    @Test
    fun `Min and max count range`() {
        drop("bandage")
        drop("bandage", 1)

        assertTrue(BotFloorItemNearby("bandage", 3, min = 2, max = 2).check(player))
        assertFalse(BotFloorItemNearby("bandage", 3, min = 3).check(player))
    }
}

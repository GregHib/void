package content.bot.behaviour.condition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player

class BotNpcNearbyTest {

    private lateinit var player: Player

    @BeforeEach
    fun setup() {
        NPCs.clear()
        NPCDefinitions.clear()
        NPCDefinitions.set(
            arrayOf(NPCDefinition(), NPCDefinition()),
            mapOf("barricade" to 0, "guard" to 1),
        )
        player = Player()
    }

    private fun spawn(id: String, dx: Int = 0) {
        NPCs.add(id, player.tile.addX(dx))
        NPCs.run()
    }

    @Test
    fun `Parse defaults to at least one`() {
        val condition = Condition.parse(listOf("npc_nearby" to listOf(mapOf("id" to "barricade"))), "test").single()

        assertEquals(BotNpcNearby("barricade", 10, min = 1), condition)
    }

    @Test
    fun `Parse radius and max`() {
        val condition = Condition.parse(listOf("npc_nearby" to listOf(mapOf("id" to "barricade", "radius" to 4, "max" to 0))), "test").single()

        assertEquals(BotNpcNearby("barricade", 4, max = 0), condition)
    }

    @Test
    fun `Matches npc within radius`() {
        spawn("barricade", 2)

        assertTrue(BotNpcNearby("barricade", 3, min = 1).check(player))
    }

    @Test
    fun `Ignores npc outside radius`() {
        spawn("barricade", 5)

        assertFalse(BotNpcNearby("barricade", 3, min = 1).check(player))
    }

    @Test
    fun `Ignores npc with different id`() {
        spawn("guard")

        assertFalse(BotNpcNearby("barricade", 3, min = 1).check(player))
    }

    @Test
    fun `Wildcard id matches`() {
        spawn("barricade")

        assertTrue(BotNpcNearby("barr*", 3, min = 1).check(player))
    }

    @Test
    fun `Max zero passes when none nearby`() {
        assertTrue(BotNpcNearby("barricade", 3, max = 0).check(player))
    }

    @Test
    fun `Max zero fails when one nearby`() {
        spawn("barricade")

        assertFalse(BotNpcNearby("barricade", 3, max = 0).check(player))
    }

    @Test
    fun `Min and max count range`() {
        spawn("barricade")
        spawn("barricade", 1)

        assertTrue(BotNpcNearby("barricade", 3, min = 2, max = 2).check(player))
        assertFalse(BotNpcNearby("barricade", 3, min = 3).check(player))
    }
}

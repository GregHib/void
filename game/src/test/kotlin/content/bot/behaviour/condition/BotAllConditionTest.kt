package content.bot.behaviour.condition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player

class BotAllConditionTest {

    private val player = Player()

    @Test
    fun `Passes when all children pass`() {
        player.start("a", 10)
        player.start("b", 10)

        assertTrue(BotAllCondition(listOf(BotHasClock("a"), BotHasClock("b"))).check(player))
    }

    @Test
    fun `Fails when any child fails`() {
        player.start("a", 10)

        assertFalse(BotAllCondition(listOf(BotHasClock("a"), BotHasClock("b"))).check(player))
    }

    @Test
    fun `Parse all children`() {
        val condition = Condition.parse(
            listOf(
                "all" to listOf(
                    mapOf("clock" to mapOf("id" to "a")),
                    mapOf("npc_nearby" to mapOf("id" to "guard", "max" to 0)),
                ),
            ),
            "test",
        ).single() as BotAllCondition

        assertEquals(listOf(BotHasClock("a"), BotNpcNearby("guard", 10, max = 0)), condition.children)
    }

    @Test
    fun `Parse enemies nearby`() {
        val condition = Condition.parse(listOf("enemies_nearby" to listOf(mapOf("radius" to 5, "max" to 0))), "test").single()

        assertEquals(BotEnemiesNearby(5, max = 0), condition)
    }

    @Test
    fun `Enemies nearby with no other players`() {
        assertFalse(BotEnemiesNearby(5, min = 1).check(player))
        assertTrue(BotEnemiesNearby(5, max = 0).check(player))
    }
}

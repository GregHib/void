package content.bot.behaviour.condition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player

class BotNotConditionTest {

    private val player = Player()

    @Test
    fun `Passes when child fails`() {
        assertTrue(BotNotCondition(BotHasClock("a")).check(player))
    }

    @Test
    fun `Fails when child passes`() {
        player.start("a", 10)

        assertFalse(BotNotCondition(BotHasClock("a")).check(player))
    }

    @Test
    fun `Keys events and priority come from child`() {
        val child = BotObjectExists("door", 1, 2)
        val condition = BotNotCondition(child)

        assertEquals(child.keys(), condition.keys())
        assertEquals(child.events(), condition.events())
        assertEquals(child.priority, condition.priority)
    }

    @Test
    fun `Parse not child`() {
        val condition = Condition.parse(
            listOf("not" to listOf(mapOf("clock" to mapOf("id" to "a")))),
            "test",
        ).single()

        assertEquals(BotNotCondition(BotHasClock("a")), condition)
    }
}

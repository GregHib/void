package content.bot.behaviour.action

import content.bot.Bot
import content.bot.FakeBehaviour
import content.bot.FakeWorld
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.condition.BotHasClock
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player

class BotWaitTest {

    private val bot = Bot(Player())

    private fun start(action: BotWait) = action.start(bot, FakeWorld(), BehaviourFrame(FakeBehaviour()))

    @Test
    fun `Waits for the ticks`() {
        assertEquals(BehaviourState.Wait(5, BehaviourState.Success), start(BotWait(5)))
    }

    @Test
    fun `Waits when the condition is met`() {
        bot.player.start("cooldown", 10)

        assertEquals(BehaviourState.Wait(5, BehaviourState.Success), start(BotWait(5, condition = BotHasClock("cooldown"))))
    }

    @Test
    fun `Skips waiting when the condition isn't met`() {
        assertEquals(BehaviourState.Success, start(BotWait(5, condition = BotHasClock("cooldown"))))
    }

    @Test
    fun `Parses an optional condition`() {
        val action = ActionParser.parse(listOf("wait" to mapOf("ticks" to 3, "if" to mapOf("clock" to mapOf("id" to "cooldown")))), "test").single() as BotWait

        assertEquals(3, action.ticks)
        assertEquals(BotHasClock("cooldown"), action.condition)
    }
}

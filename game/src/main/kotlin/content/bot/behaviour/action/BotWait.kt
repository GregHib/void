package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.Condition
import world.gregs.voidps.type.random

/**
 * Waits for [ticks] (or a random amount up to [maxTicks]), or doesn't wait at all when [condition] is set and not met.
 */
data class BotWait(val ticks: Int, val state: BehaviourState = BehaviourState.Success, val condition: Condition? = null, val maxTicks: Int = ticks) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (condition != null && !condition.check(bot.player)) {
            return BehaviourState.Success
        }
        return BehaviourState.Wait(if (maxTicks > ticks) random.nextInt(ticks, maxTicks + 1) else ticks, state)
    }
}

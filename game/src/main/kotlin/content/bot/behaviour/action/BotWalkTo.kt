package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.random

data class BotWalkTo(val x: Int, val y: Int, val radius: Int = 4) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        // Spread bots heading to the same node so they don't arrive in a single clump
        val offsetX = if (radius == 0) 0 else random.nextInt(-1, 2)
        val offsetY = if (radius == 0) 0 else random.nextInt(-1, 2)
        world.execute(bot.player, Walk(x + offsetX, y + offsetY))
        return BehaviourState.Running
    }

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame) = when {
        arrived(bot) -> BehaviourState.Success
        bot.mode is EmptyMode && GameLoop.tick - bot.steps.last > 10 -> BehaviourState.Failed(Reason.Stuck)
        else -> BehaviourState.Running
    }

    fun arrived(bot: Bot) = bot.tile.within(x, y, bot.tile.level, radius)
}

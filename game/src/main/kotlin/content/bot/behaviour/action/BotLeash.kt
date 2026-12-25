package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode

/**
 * Reactive action which stops a bot inside [area] from chasing a player out of it, including one it's only fighting back.
 * Bots which are still on their way to the area aren't held back.
 */
data class BotLeash(val area: String) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val area = Areas[area]
        val target = BotFightPlayer.engaged(bot) ?: return null
        if (bot.tile in area && target.tile !in area) {
            bot.player.mode = EmptyMode
            bot.chase = null
        }
        return null
    }
}

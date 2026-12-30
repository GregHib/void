package content.bot.behaviour.condition

import content.bot.bot
import content.bot.isBot
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * What kind of weapon the bot is being attacked with, with a [delay] only once it has been noticed for a tick
 */
data class BotAttackerStyle(val equals: Set<String>, val delay: Boolean = false) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        if (!player.isBot) return false
        val context = player.bot.combatContext ?: return false
        val style = context.incomingAttackStyle ?: return false
        return style in equals && (!delay || style == context.previousAttackStyle)
    }
}

package content.bot.behaviour.condition

import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * The player being fought is attacking back
 */
object BotTargetFightingBack : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        val target = player.combatTarget() ?: return false
        return target.combatTarget() === player
    }
}

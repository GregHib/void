package content.bot.behaviour.condition

import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel

/**
 * The combat level of the player being fought minus the bot's own is within [min] and [max]
 */
data class BotTargetCombatDifference(val min: Int? = null, val max: Int? = null) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        val target = player.combatTarget() ?: return false
        return inRange(target.combatLevel - player.combatLevel, min, max)
    }
}

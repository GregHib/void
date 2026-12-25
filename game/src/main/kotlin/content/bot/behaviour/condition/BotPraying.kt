package content.bot.behaviour.condition

import content.skill.prayer.praying
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Has any of the prayers [ids] active
 */
data class BotPraying(val ids: Set<String>) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player) = ids.any { player.praying(it) }
}

package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Passes for a fixed [percent] of bots, the same ones every time, so a share of a role takes a risk (such as leaving their post)
 * while the rest stay put, instead of every bot flickering between the two.
 */
data class BotBoldness(val percent: Int) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()

    override fun check(player: Player): Boolean = (player.index * 37 + 11) % 100 < percent
}

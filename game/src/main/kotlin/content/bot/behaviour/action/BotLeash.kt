package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Reactive action which stops a bot from chasing a player out of [area], although it carries on with one it can attack from
 * where it is. Goes by where the target is, as a bot at the edge can already have taken a step out after them.
 */
data class BotLeash(val area: String) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val area = Areas[area]
        val target = BotFightPlayer.engaged(bot) ?: return null
        if (target.tile !in area && !inReach(bot.player, target)) {
            bot.player.mode = EmptyMode
            bot.chase = null
        }
        return null
    }

    companion object {
        /**
         * Whether [player] can attack [target] without moving
         */
        fun inReach(player: Player, target: Player, magic: Boolean = player.contains("autocast")): Boolean {
            val movement = CombatMovement(player, target)
            return if (magic) movement.arrived(MAGIC_RANGE) else movement.inAttackRange()
        }

        private const val MAGIC_RANGE = 10
    }
}

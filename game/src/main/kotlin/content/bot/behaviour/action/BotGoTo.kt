package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import content.bot.behaviour.navigation.NavigationShortcut
import content.bot.behaviour.setup.Resolver
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Area
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * Walks to the area [target], then when [spread] is set on to a random tile inside it so groups of bots
 * heading to the same place fan out instead of stopping in a clump at its edge.
 * With [scatter] bots already inside the area do the same, for areas where bots are placed in a clump by teleport,
 * although 30% of them stay where they are.
 */
data class BotGoTo(val target: String, val condition: Condition? = null, val spread: Boolean = false, val scatter: Boolean = false) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (condition != null && !condition.check(bot.player)) {
            return BehaviourState.Success
        }
        val def = Areas.getOrNull(target) ?: return BehaviourState.Failed(Reason.Invalid("No areas found with id '$target'."))
        if (bot.tile in def.area && !scatter) {
            return BehaviourState.Success
        }
        return BehaviourState.Running
    }

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (bot.mode != EmptyMode) {
            return BehaviourState.Running
        }
        val def = Areas.getOrNull(target) ?: return BehaviourState.Failed(Reason.Invalid("No areas found with id '$target'."))
        if (bot.tile in def.area) {
            return if (spread || scatter) settle(bot, world, def.area) else BehaviourState.Success
        }

        // A route ends within a few tiles of its last node, which can leave a bot just short of the area
        val near = def.area.random()
        if (near.level == bot.tile.level && bot.tile.distanceTo(near) <= FINISH_DISTANCE && world.canWalkTo(bot.player, near)) {
            world.execute(bot.player, Walk(near.x, near.y))
            return BehaviourState.Running
        }

        val list = mutableListOf<Int>()
        val success = world.find(bot.player, list, target)
        return queueRoute(success, list, world, bot, target)
    }

    /**
     * Walks to a random tile of [area], finishing once the bot is idle again (arrived or blocked)
     */
    private fun settle(bot: Bot, world: BotWorld, area: Area): BehaviourState {
        val player = bot.player
        if (player.contains(SPREAD)) {
            player.clear(SPREAD)
            return BehaviourState.Success
        }
        // Some bots stay where they are
        if (scatter && random.nextInt(100) < STAY_CHANCE) {
            return BehaviourState.Success
        }
        val tile = area.random()
        if (tile.level != bot.tile.level || tile == bot.tile) {
            return BehaviourState.Success
        }
        player[SPREAD] = true
        world.execute(player, Walk(tile.x, tile.y))
        return BehaviourState.Running
    }

    companion object {
        private const val SPREAD = "go_to_spreading"
        private const val STAY_CHANCE = 30
        private const val FINISH_DISTANCE = 12

        internal fun queueRoute(success: Boolean, list: MutableList<Int>, world: BotWorld, bot: Bot, target: String): BehaviourState {
            if (!success) {
                return BehaviourState.Failed(Reason.NoRoute)
            }
            val actions = mutableListOf<BotAction>()
            var nav: NavigationShortcut? = null
            for (edge in list) {
                val shortcut = world.shortcut(edge)
                if (shortcut != null) {
                    nav = shortcut
                } else {
                    actions.addAll(world.actions(edge) ?: continue)
                }
            }
            if (actions.isNotEmpty()) {
                bot.queue(BehaviourFrame(Resolver("go_to_$target", 0, TimeUnit.SECONDS.toTicks(60), actions = actions)))
            }
            if (nav != null) {
                bot.queue(BehaviourFrame(nav))
            }
            if (bot.frames.isEmpty()) {
                return BehaviourState.Failed(Reason.NoRoute)
            }
            return BehaviourState.Running
        }
    }
}

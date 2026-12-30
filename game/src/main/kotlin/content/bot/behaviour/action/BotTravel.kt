package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.entity.effect.frozen
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.type.Tile

/**
 * A route a bot is following to [destination]. Kept on the bot instead of in its own [BehaviourFrame]
 * so the action using it can change its mind on any tick.
 */
class BotTravel(val destination: Tile, private val actions: List<BotAction>) {
    private val planned = GameLoop.tick
    private var index = 0
    private var started = false

    private var last = Tile.EMPTY
    private var moved = GameLoop.tick

    /**
     * Whether [target] is somewhere else by now, routes are too expensive to plan every tick
     */
    fun outdated(target: Tile) = destination.distanceTo(target) !in 0..12 && GameLoop.tick - planned >= 10

    fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (bot.tile != last || bot.player.delayed || bot.player.frozen) {
            last = bot.tile
            moved = GameLoop.tick
        } else if (GameLoop.tick - moved > STUCK_TICKS) {
            return BehaviourState.Failed(Reason.Stuck)
        }
        if (bot.player.delayed) {
            return BehaviourState.Running
        }
        if (bot.mode is CombatMovement || bot.mode is PlayerOnPlayerInteract) {
            bot.player.mode = EmptyMode
            started = false
        }
        while (index < actions.size) {
            val action = actions[index]
            val state = when {
                !started -> action.start(bot, world, frame)
                // Something else stopped them walking
                action is BotWalkTo && bot.mode is EmptyMode && !action.arrived(bot) -> action.start(bot, world, frame)
                else -> action.update(bot, world, frame) ?: BehaviourState.Running
            }
            started = true
            if (state != BehaviourState.Success) {
                return if (state is BehaviourState.Failed) state else BehaviourState.Running
            }
            index++
            started = false
        }
        return BehaviourState.Success
    }

    companion object {
        private const val STUCK_TICKS = 15
        private const val LOST_STEPS = 12

        /**
         * Route to [tile], or a short walk towards it when [bot] is somewhere it doesn't know the way from
         */
        fun to(bot: Bot, world: BotWorld, tile: Tile): BotTravel {
            val route = mutableListOf<Int>()
            if (!world.find(bot.player, route, tile)) {
                val x = bot.tile.x + (tile.x - bot.tile.x).coerceIn(-LOST_STEPS, LOST_STEPS)
                val y = bot.tile.y + (tile.y - bot.tile.y).coerceIn(-LOST_STEPS, LOST_STEPS)
                return BotTravel(tile, listOf(BotWalkTo(x, y)))
            }
            return BotTravel(tile, route.flatMap { world.actions(it).orEmpty() } + BotWalkTo(tile.x, tile.y, radius = 1))
        }
    }
}

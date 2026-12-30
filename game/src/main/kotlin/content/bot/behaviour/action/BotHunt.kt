package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.BotTarget.Companion.combatTarget
import content.bot.behaviour.condition.Condition
import content.bot.isBot
import content.entity.player.effect.energy.energyPercent
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.random

/**
 * Tracks down the player named by the variable [target], keeps up with the leader of its team,
 * or otherwise wanders between the areas tagged [spots] until [success], usually finding somebody to fight.
 * With a [leash] other bots are only tracked down when they're within that many tiles, players always are.
 */
data class BotHunt(val spots: String, val target: String, val success: Condition, val leash: Int = 0) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        bot.travel = null
        return BehaviourState.Running
    }

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (player.dead) {
            return BehaviourState.Running
        }
        val leader = bot.team?.leader?.takeIf { it != bot }
        bot.quarry = (leader?.player?.combatTarget() ?: quarry(player))?.takeIf { !bot.ignores(it) }
        if (success.check(player)) {
            bot.travel = null
            // Nothing is attacked while still walking
            player.mode = EmptyMode
            return BehaviourState.Success
        }
        val following = if (leader != null) leader.player else bot.quarry
        // Saves energy for fights and escapes
        if (!player.running && player.energyPercent() > 60) {
            player.running = true
        } else if (player.running && following == null && player.energyPercent() < 40) {
            player.running = false
        }
        if (following != null) {
            return follow(bot, world, frame, following)
        }
        return roam(bot, world, frame)
    }

    private fun quarry(player: Player): Player? {
        val target = Players.findByAccount(player[target] ?: return null) ?: return null
        if (leash > 0 && target.isBot && !player.tile.within(target.tile, leash)) {
            return null
        }
        return target.takeIf { !it.dead && it["in_wilderness", false] }
    }

    private fun follow(bot: Bot, world: BotWorld, frame: BehaviourFrame, target: Player): BehaviourState {
        val distance = bot.tile.distanceTo(target.tile)
        if (distance in 0..3) {
            return BehaviourState.Running
        }
        if (distance in 0..CLOSE && world.canReach(bot.player, target)) {
            bot.travel = null
            if (bot.mode is EmptyMode || bot.steps.isEmpty()) {
                world.execute(bot.player, Walk(target.tile.x, target.tile.y))
            }
            return BehaviourState.Running
        }
        if (bot.travel?.outdated(target.tile) != false) {
            bot.travel = BotTravel.to(bot, world, target.tile)
        }
        return travel(bot, world, frame)
    }

    private fun roam(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (bot.player.hasClock(LOITER)) {
            return BehaviourState.Running
        }
        if (bot.travel == null) {
            val tile = Areas.tagged(spots).random(random).area.random(bot.player) ?: return BehaviourState.Running
            bot.travel = BotTravel.to(bot, world, tile)
        }
        return travel(bot, world, frame)
    }

    private fun travel(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val state = bot.travel?.update(bot, world, frame)
        if (state != BehaviourState.Running) {
            bot.travel = null
            bot.player.start(LOITER, random.nextInt(5, 40))
        }
        return BehaviourState.Running
    }

    private companion object {
        private const val CLOSE = 14
        private const val LOITER = "bot_loitering"
    }
}

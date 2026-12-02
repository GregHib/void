package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.entity.combat.Target
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractObject
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.type.Tile

/**
 * Follows a [target] a bot was fighting up and down stairs and ladders, by using whichever
 * is next to where the target was last seen on the bot's floor.
 */
class BotChase(val target: Player) {
    private val lastSeen = mutableMapOf<Int, Tile>()

    /**
     * Several actions can follow the same target, so only the first update each tick does anything
     */
    private var updated = -1
    private var result: BehaviourState? = null

    init {
        lastSeen[floor(target.tile)] = target.tile
    }

    /**
     * Ticks spent on a different floor to the [target]
     */
    private var ticks = 0

    /**
     * @return the new state while following, or null when there's nothing to follow e.g. both are on the same floor
     */
    fun update(bot: Bot, world: BotWorld, radius: Int): BehaviourState? {
        if (updated == GameLoop.tick) {
            return result
        }
        updated = GameLoop.tick
        result = follow(bot, world, radius)
        return result
    }

    private fun follow(bot: Bot, world: BotWorld, radius: Int): BehaviourState? {
        val player = bot.player
        if (player.dead || target.dead || Players.indexed(target.index) !== target) {
            return stop(bot)
        }
        if (Areas.tagged(STOP_TAG).any { target.tile in it.area }) {
            // Safe, nothing to gain by following
            stopFighting(bot)
            return stop(bot)
        }
        val targetFloor = floor(target.tile)
        val floor = floor(player.tile)
        lastSeen[targetFloor] = target.tile
        if (floor == targetFloor) {
            if (player.tile.distanceTo(target.tile) > radius * 2) {
                return stop(bot)
            }
            if (ticks == 0) {
                return null
            }
            // Caught up, carry on fighting
            ticks = 0
            return attack(bot, world)
        }
        stopFighting(bot)
        if (++ticks > TIMEOUT) {
            return stop(bot)
        }
        // Walking to, or climbing, the stairs
        if (player.delayed || bot.mode !is EmptyMode) {
            return BehaviourState.Running
        }
        val tile = lastSeen[floor] ?: return stop(bot)
        if (player.tile.distanceTo(tile) > radius * 2) {
            return stop(bot)
        }
        val option = if (targetFloor > floor) "Climb-up" else "Climb-down"
        return if (climb(player, world, tile, option)) BehaviourState.Running else stop(bot)
    }

    /**
     * Combat movement keeps hold of a bot when its target has left, so it can't walk to the stairs
     */
    private fun stopFighting(bot: Bot) {
        if (bot.mode is PlayerOnPlayerInteract || bot.mode is CombatMovement) {
            bot.player.mode = EmptyMode
        }
    }

    private fun stop(bot: Bot): BehaviourState? {
        bot.chase = null
        return null
    }

    private fun attack(bot: Bot, world: BotWorld): BehaviourState? {
        val player = bot.player
        val option = player.options.indexOf("Attack")
        if (option == -1 || bot.mode !is EmptyMode || !Target.attackable(player, target, message = false)) {
            return null
        }
        return if (world.execute(player, InteractPlayer(target.index, option))) BehaviourState.Running else stop(bot)
    }

    private fun climb(player: Player, world: BotWorld, start: Tile, option: String): Boolean {
        for (tile in Spiral.spiral(start, SEARCH_RADIUS)) {
            for (obj in GameObjects.at(tile)) {
                val index = obj.def(player).options?.indexOf(option) ?: continue
                if (index != -1) {
                    return world.execute(player, InteractObject(obj.intId, obj.x, obj.y, index + 1))
                }
            }
        }
        return false
    }

    /**
     * Cellars are on the same level as the ground floor, but far to the north,
     * and [ELEVATED_TAG] areas such as castle walls are only reachable by climbing stairs.
     */
    private fun floor(tile: Tile): Int {
        if (tile.y >= UNDERGROUND) {
            return -1
        }
        val elevated = Areas.tagged(ELEVATED_TAG).firstOrNull { tile in it.area }
        if (elevated != null) {
            return ELEVATED + (elevated.name.hashCode() and 0xffff)
        }
        return tile.level
    }

    private companion object {
        private const val TIMEOUT = 30
        private const val SEARCH_RADIUS = 4
        private const val UNDERGROUND = 6400
        private const val ELEVATED = 1000
        private const val ELEVATED_TAG = "chase_elevated"
        private const val STOP_TAG = "chase_stop"
    }
}

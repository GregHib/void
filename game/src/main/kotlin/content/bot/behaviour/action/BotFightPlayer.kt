package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import content.bot.weightedRandom
import content.entity.combat.Target
import content.entity.effect.frozen
import content.skill.melee.weapon.fightStyle
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnFloorItemInteract
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractFloorItem
import world.gregs.voidps.network.client.instruction.InteractPlayer
import world.gregs.voidps.type.Tile
import kotlin.math.abs

data class BotFightPlayer(
    val delay: Int = 0,
    val success: Condition? = null,
    val radius: Int = 10,
    val lootOverValue: Int = 0,
    val lootStrategy: BotLootStrategy = BotLootStrategy.DEFAULT,
    val area: String? = null,
    val chase: Condition? = null,
    /**
     * Checked against each enemy in [radius], the nearest match is attacked before any other enemy,
     * switching to it mid-fight if one comes into range.
     */
    val priority: Condition? = null,
    /**
     * Leaves players alone for a while when there's no way to get to them
     */
    val giveUp: Boolean = false,
    /**
     * Steps away from frozen targets when fighting with ranged or magic
     */
    val kite: Boolean = false,
    /**
     * Stands on frozen targets between melee attacks and while eating, see [BotStepUnder]
     */
    val stepUnder: Boolean = false,
) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        // Chasing comes before success, as there are no enemies nearby once a target has changed floor
        val following = follow(bot, world)
        if (following != null) {
            return following
        }
        val state = fight(bot, world)
        if (state == BehaviourState.Success) {
            bot.chase = null
        }
        return state
    }

    private fun follow(bot: Bot, world: BotWorld): BehaviourState? {
        if (chase == null || !chase.check(bot.player)) {
            bot.chase = null
            return null
        }
        val engaged = (bot.mode as? PlayerOnPlayerInteract)?.target ?: (bot.mode as? CombatMovement)?.target as? Player
        if (engaged != null && engaged !== bot.chase?.target) {
            bot.chase = BotChase(engaged)
        }
        return bot.chase?.update(bot, world, radius)
    }

    private fun fight(bot: Bot, world: BotWorld) = when {
        // Success first so a retreat-by-teleport (bot now outside `area`) can complete the
        // activity even at low HP — otherwise eat() spins forever when food is exhausted.
        success?.check(bot.player) == true -> BehaviourState.Success
        stepUnder && steppedUnder(bot, world) -> BehaviourState.Running
        kite && kited(bot, world) -> BehaviourState.Running
        bot.mode is PlayerOnPlayerInteract -> handleEngaged(bot, world)
        // Once an attack has started the interaction is replaced by combat movement
        bot.mode is CombatMovement && (priority != null || bot.quarry != null) -> switchToPriority(bot, world)
        bot.mode is PlayerOnFloorItemInteract -> BehaviourState.Running
        bot.mode is EmptyMode -> search(bot, world)
        else -> null
    }

    private fun engaged(bot: Bot): Player? = (bot.mode as? PlayerOnPlayerInteract)?.target ?: (bot.mode as? CombatMovement)?.target as? Player

    private fun steppedUnder(bot: Bot, world: BotWorld): Boolean {
        val target = engaged(bot) ?: BotStepUnder.target(bot) ?: return false
        return BotStepUnder.update(bot, world, target)
    }

    private fun kited(bot: Bot, world: BotWorld): Boolean {
        val player = bot.player
        val target = engaged(bot) ?: return false
        BotKite.anchor(bot, target)
        if (player.fightStyle == "melee" || player.frozen) return false
        return BotKite.stepAway(bot, world, target, area)
    }

    private fun handleEngaged(bot: Bot, world: BotWorld): BehaviourState {
        val mode = bot.mode as PlayerOnPlayerInteract
        if (targetGone(bot, mode.target)) {
            // Target has clearly left (different level or far outside our scan radius — typical
            // sign of a teleport-out). Clear the stale interact so search() picks a new target
            // when the activity loops back via restart.
            bot.player.mode = EmptyMode
        } else {
            val preferred = preferred(bot, mode.target)
            if (preferred != null) {
                val option = bot.player.options.indexOf("Attack")
                if (option != -1 && world.execute(bot.player, InteractPlayer(preferred.index, option))) {
                    return BehaviourState.Running
                }
            }
        }
        BotArenaCenter.maybeRecenter(bot, world, area)
        return if (success == null) BehaviourState.Success else BehaviourState.Running
    }

    /**
     * Swaps the current target for the one [preferred] in range
     */
    private fun switchToPriority(bot: Bot, world: BotWorld): BehaviourState? {
        val target = (bot.mode as? CombatMovement)?.target as? Player ?: return null
        val preferred = preferred(bot, target) ?: return null
        val option = bot.player.options.indexOf("Attack")
        if (option == -1 || !world.execute(bot.player, InteractPlayer(preferred.index, option))) {
            return null
        }
        return BehaviourState.Running
    }

    /**
     * The bot's quarry or a [priority] enemy in range when [target] isn't one already
     */
    private fun preferred(bot: Bot, target: Player): Player? {
        if (target == bot.quarry) {
            return null
        }
        val quarry = quarry(bot, radius)
        if (quarry != null || priority == null || priority.check(target)) {
            return quarry
        }
        return pickTarget(bot, priority)
    }

    /**
     * Cheap, non-throwing "target obviously left" check. Avoids the heavier attackable/dead
     * checks to stay compatible with relaxed mocks in tests where those properties aren't stubbed.
     */
    private fun targetGone(bot: Bot, target: Player): Boolean {
        if (target.tile.level != bot.player.tile.level) return true
        return bot.player.tile.distanceTo(target.tile) > radius * 2
    }

    private fun search(bot: Bot, world: BotWorld): BehaviourState {
        val player = bot.player
        val attackOption = player.options.indexOf("Attack")
        if (player.hasClock("loot_pending")) {
            val lootResult = takeLoot(bot, world)
            if (lootResult != null) return lootResult
            // Nothing eligible at the recorded drop tile; stop scanning until the next kill.
            player.stop("loot_pending")
            player.clear("loot_drop_tile")
        }
        if (attackOption == -1) {
            return handleNoTarget()
        }
        val target = (if (priority != null) pickTarget(bot, priority) else null) ?: pickTarget(bot)
        if (target != null && giveUp && unreachable(world, player, target)) {
            bot.ignore(target)
            return BehaviourState.Running
        }
        if (target != null && BotStepUnder.coveredBy(bot, target)) {
            return BehaviourState.Running
        }
        if (target != null) {
            val valid = world.execute(bot.player, InteractPlayer(target.index, attackOption))
            if (!valid) {
                return BehaviourState.Failed(Reason.Invalid("Invalid player interaction: ${target.index} $attackOption"))
            }
            // Open a brief window for fight-start reactives (e.g. boost potions) to fire once
            // per new engagement; gated on this clock so they don't re-drink on every decay tick.
            bot.player.start("fight_starting", 5)
            return BehaviourState.Running
        }
        if (BotArenaCenter.maybeRecenter(bot, world, area)) return BehaviourState.Running
        return handleNoTarget()
    }

    private fun takeLoot(bot: Bot, world: BotWorld): BehaviourState? {
        val player = bot.player
        val packed = player.get<Int>("loot_drop_tile") ?: return null
        val dropTile = Tile(packed)
        var bestItem: FloorItem? = null
        var bestScore = Long.MIN_VALUE
        for (item in FloorItems.at(dropTile)) {
            if (!isLootable(player, item)) continue
            if (!lootStrategy.ranks()) {
                return executeTake(bot, world, item)
            }
            val score = lootStrategy.score(item)
            if (score > bestScore) {
                bestScore = score
                bestItem = item
            }
        }
        return bestItem?.let { executeTake(bot, world, it) }
    }

    private fun isLootable(player: Player, item: FloorItem): Boolean {
        if (item.owner != player.accountName) return false
        if (item.def.cost <= lootOverValue) return false
        if (!lootStrategy.accepts(item)) return false
        // Reserve one inventory slot (e.g. for weapon switches) unless the item can stack onto an existing pile.
        val inv = player.inventory
        val canStack = item.def.stackable == 1 && inv.indexOf(item.id) >= 0
        if (inv.spaces <= 1 && !canStack) return false
        return true
    }

    private fun executeTake(bot: Bot, world: BotWorld, item: FloorItem): BehaviourState {
        val index = item.def.floorOptions.indexOf("Take")
        val valid = world.execute(bot.player, InteractFloorItem(item.def.id, item.tile.x, item.tile.y, index))
        if (!valid) {
            return BehaviourState.Failed(Reason.Invalid("Invalid floor item interaction: $item $index"))
        }
        return BehaviourState.Running
    }

    private fun pickTarget(bot: Bot, filter: Condition? = null): Player? = nearestEnemy(bot, radius, filter)

    private fun handleNoTarget(): BehaviourState {
        if (success == null) {
            return BehaviourState.Failed(Reason.NoTarget)
        }
        if (delay > 0) {
            return BehaviourState.Wait(delay, BehaviourState.Running)
        }
        return BehaviourState.Running
    }

    companion object {
        /**
         * The nearest attackable player within [radius] of [bot] which matches [filter]
         */
        fun nearestEnemy(bot: Bot, radius: Int, filter: Condition? = null): Player? {
            if (bot.combatContext?.hasEnemy(filter) == false) {
                return null
            }
            if (filter == null) {
                quarry(bot, radius)?.let { return it }
            }
            // Weighted towards the closest few matches so a group of bots doesn't all pile onto the same target
            val candidates = ArrayList<Player>(CANDIDATES)
            for (tile in Spiral.spiral(bot.player.tile, radius)) {
                for (enemy in enemiesAt(bot, tile)) {
                    if (filter == null || filter.check(enemy)) {
                        candidates.add(enemy)
                    }
                }
                if (candidates.size >= CANDIDATES) break
            }
            if (candidates.size <= 1) return candidates.firstOrNull()
            return candidates.mapIndexed { index, player -> player to (CANDIDATES - index) * (CANDIDATES - index) }.weightedRandom()
        }

        /**
         * Whether there's no way for [player] to attack [target], including when all that's between them is a fence
         */
        fun unreachable(world: BotWorld, player: Player, target: Player): Boolean {
            val beside = abs(player.tile.x - target.tile.x) + abs(player.tile.y - target.tile.y) == 1
            if (!beside && world.canReach(player, target)) {
                return false
            }
            return (!beside && player.fightStyle == "melee") || !world.canSee(player, target)
        }

        /**
         * [Bot.quarry] when they're within [radius] and can be attacked
         */
        fun quarry(bot: Bot, radius: Int): Player? {
            val quarry = bot.quarry ?: return null
            return quarry.takeIf { bot.player.tile.within(it.tile, radius) && it in enemiesAt(bot, it.tile) }
        }

        private const val CANDIDATES = 4

        internal fun enemiesAt(bot: Bot, tile: Tile): List<Player> {
            val context = bot.combatContext
            if (context != null) {
                return context.enemiesByTile[tile.id] ?: emptyList()
            }
            val player = bot.player
            return Players.at(tile).filter { it !== player && !it.dead && Target.attackable(player, it, message = false) }
        }
    }
}

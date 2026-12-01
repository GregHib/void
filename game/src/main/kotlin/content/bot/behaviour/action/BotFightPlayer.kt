package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import content.entity.combat.Target
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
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

data class BotFightPlayer(
    val delay: Int = 0,
    val success: Condition? = null,
    val radius: Int = 10,
    val lootOverValue: Int = 0,
    val lootStrategy: BotLootStrategy = BotLootStrategy.DEFAULT,
    val area: String? = null,
    val chase: Condition? = null,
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
        val engaged = (bot.mode as? PlayerOnPlayerInteract)?.target
        if (engaged != null && engaged !== bot.chase?.target) {
            bot.chase = BotChase(engaged)
        }
        return bot.chase?.update(bot, world, radius)
    }

    private fun fight(bot: Bot, world: BotWorld) = when {
        // Success first so a retreat-by-teleport (bot now outside `area`) can complete the
        // activity even at low HP — otherwise eat() spins forever when food is exhausted.
        success?.check(bot.player) == true -> BehaviourState.Success
        bot.mode is PlayerOnPlayerInteract -> handleEngaged(bot, world)
        bot.mode is PlayerOnFloorItemInteract -> BehaviourState.Running
        bot.mode is EmptyMode -> search(bot, world)
        else -> null
    }

    private fun handleEngaged(bot: Bot, world: BotWorld): BehaviourState {
        val mode = bot.mode as PlayerOnPlayerInteract
        if (targetGone(bot, mode.target)) {
            // Target has clearly left (different level or far outside our scan radius — typical
            // sign of a teleport-out). Clear the stale interact so search() picks a new target
            // when the activity loops back via restart.
            bot.player.mode = EmptyMode
        }
        BotArenaCenter.maybeRecenter(bot, world, area)
        return if (success == null) BehaviourState.Success else BehaviourState.Running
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
        val target = pickTarget(bot)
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

    private fun pickTarget(bot: Bot): Player? {
        for (tile in Spiral.spiral(bot.player.tile, radius)) {
            val first = enemiesAt(bot, tile).firstOrNull()
            if (first != null) return first
        }
        return null
    }

    private fun enemiesAt(bot: Bot, tile: Tile): List<Player> {
        val context = bot.combatContext
        if (context != null) {
            return context.enemiesByTile[tile.id] ?: emptyList()
        }
        val player = bot.player
        return Players.at(tile).filter { it !== player && !it.dead && Target.attackable(player, it, message = false) }
    }

    private fun handleNoTarget(): BehaviourState {
        if (success == null) {
            return BehaviourState.Failed(Reason.NoTarget)
        }
        if (delay > 0) {
            return BehaviourState.Wait(delay, BehaviourState.Running)
        }
        return BehaviourState.Running
    }
}

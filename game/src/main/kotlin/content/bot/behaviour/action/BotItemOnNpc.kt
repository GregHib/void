package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnNPCInteract
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC

/**
 * Use inventory [item] on the nearest npc matching [id] within [radius] tiles.
 * Skipped when [condition] doesn't hold, without a [success] condition it completes once the item has been used.
 */
data class BotItemOnNpc(
    val item: String,
    val id: String,
    val radius: Int = 10,
    val delay: Int = 0,
    val condition: Condition? = null,
    val success: Condition? = null,
) : BotAction {
    override fun start(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        if (condition != null && !condition.check(bot.player)) {
            return BehaviourState.Success
        }
        if (success != null && success.check(bot.player)) {
            return BehaviourState.Success
        }
        return BehaviourState.Running
    }

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame) = when {
        condition != null && !condition.check(bot.player) -> BehaviourState.Success
        success?.check(bot.player) == true -> BehaviourState.Success
        bot.mode is PlayerOnNPCInteract -> if (success == null) BehaviourState.Success else BehaviourState.Running
        bot.mode is EmptyMode -> search(bot, world)
        else -> null
    }

    private fun search(bot: Bot, world: BotWorld): BehaviourState {
        val inventory = bot.player.inventory
        val slot = inventory.indexOf(item)
        if (slot == -1) {
            return BehaviourState.Failed(Reason.Invalid("No inventory item '$item'."))
        }
        val itemId = inventory[slot].def.id
        for (tile in Spiral.spiral(bot.tile, radius)) {
            for (npc in NPCs.at(tile)) {
                if (!wildcardEquals(id, npc.id)) {
                    continue
                }
                val valid = world.execute(bot.player, InteractInterfaceNPC(npc.index, 149, 0, itemId, slot))
                if (!valid) {
                    return BehaviourState.Failed(Reason.Invalid("Invalid item on npc: $item:$slot -> $npc."))
                }
                return BehaviourState.Running
            }
        }
        if (success == null) {
            return BehaviourState.Failed(Reason.NoTarget)
        }
        if (delay > 0) {
            return BehaviourState.Wait(delay, BehaviourState.Running)
        }
        return BehaviourState.Running
    }
}

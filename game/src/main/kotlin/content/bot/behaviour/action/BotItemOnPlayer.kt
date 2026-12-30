package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import content.entity.combat.Target
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.ItemOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractInterfacePlayer

/**
 * Use inventory [item] on the nearest team-mate within [radius] tiles who matches [target], breaking off a fight to do so.
 * Completes once there's nobody left who needs it, the item runs out or [condition] doesn't hold.
 */
data class BotItemOnPlayer(
    val item: String,
    val target: Condition,
    val radius: Int = 10,
    val condition: Condition? = null,
) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val player = bot.player
        if (player.delayed || bot.mode is ItemOnPlayerInteract) {
            return BehaviourState.Running
        }
        if (condition != null && !condition.check(player)) {
            return BehaviourState.Success
        }
        if (bot.mode !is EmptyMode && bot.mode !is CombatMovement) {
            return null
        }
        val slot = player.inventory.items.indexOfFirst { it.isNotEmpty() && wildcardEquals(item, it.id) }
        if (slot == -1) {
            return BehaviourState.Success
        }
        val mate = nearest(player, world) ?: return BehaviourState.Success
        if (!world.execute(player, InteractInterfacePlayer(mate.index, 149, 0, player.inventory[slot].def.id, slot))) {
            return BehaviourState.Failed(Reason.Invalid("Invalid item on player: $item:$slot -> $mate."))
        }
        return BehaviourState.Running
    }

    private fun nearest(player: Player, world: BotWorld): Player? {
        val team = Target.alliedTeam(player) ?: return null
        for (tile in Spiral.spiral(player.tile, radius)) {
            for (other in Players.at(tile)) {
                if (other !== player && !other.dead && Target.alliedTeam(other) == team && target.check(other) && world.canReach(player, other)) {
                    return other
                }
            }
        }
        return null
    }
}

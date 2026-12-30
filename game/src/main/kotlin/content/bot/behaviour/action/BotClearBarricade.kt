package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.Condition
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractInterfaceNPC
import world.gregs.voidps.network.client.instruction.InteractNPC

/**
 * Reactive action which clears the way when a bot that is trying to get somewhere hasn't moved for [stuckTicks]
 * and an npc matching [id] (a barricade) is within [radius] tiles.
 * Prefers an explosive potion, then a tinderbox (burning barricades are left to burn down), otherwise attacks it.
 */
data class BotClearBarricade(
    val id: String = "castle_wars_barricade_*",
    val radius: Int = 2,
    val stuckTicks: Int = 6,
    val condition: Condition? = null,
) : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val player = bot.player
        if (player.dead || (condition != null && !condition.check(player))) {
            return null
        }
        if (!trying(bot, player)) {
            player.clear(SINCE)
            return null
        }
        val tick = GameLoop.tick
        // Counted from when it wanted to go somewhere, or a bot stood about beside a barricade would seem stuck as it set off
        val since: Int = player.getOrPut(SINCE) { tick }
        if (tick - maxOf(player.steps.last, since) <= stuckTicks || tick - player[COOLDOWN, 0] < RETRY_TICKS) {
            return null
        }
        val barricade = nearest(player) ?: return null
        if (clear(player, world, barricade)) {
            player[COOLDOWN] = tick
        }
        return null
    }

    /**
     * Whether the bot wants to move somewhere, and isn't already hitting a barricade or fighting someone in range
     */
    private fun trying(bot: Bot, player: Player): Boolean {
        val mode = bot.mode
        if (mode is CombatMovement) {
            val target = mode.target
            if (target is NPC) {
                return !wildcardEquals(id, target.id)
            }
            return !mode.inAttackRange()
        }
        return mode is Interact || bot.destination() != null
    }

    private fun nearest(player: Player): NPC? {
        for (tile in Spiral.spiral(player.tile, radius)) {
            for (npc in NPCs.at(tile)) {
                if (wildcardEquals(id, npc.id) && !npc.transformId.endsWith("burning")) {
                    return npc
                }
            }
        }
        return null
    }

    private fun clear(player: Player, world: BotWorld, npc: NPC): Boolean {
        val inventory = player.inventory
        for (item in ITEMS) {
            val slot = inventory.indexOf(item)
            if (slot != -1) {
                return world.execute(player, InteractInterfaceNPC(npc.index, 149, 0, inventory[slot].def.id, slot))
            }
        }
        val option = npc.def(player).options.indexOf("Attack")
        if (option == -1) {
            return false
        }
        return world.execute(player, InteractNPC(npc.index, option + 1))
    }

    companion object {
        private const val COOLDOWN = "clear_barricade_tick"
        private const val SINCE = "clear_barricade_since"
        private const val RETRY_TICKS = 8
        private val ITEMS = listOf("explosive_potion", "explosive_potion_soul_wars", "tinderbox")
    }
}

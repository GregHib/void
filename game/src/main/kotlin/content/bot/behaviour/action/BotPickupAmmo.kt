package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.Condition
import content.entity.combat.attackers
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.Spiral
import world.gregs.voidps.network.client.instruction.InteractFloorItem
import world.gregs.voidps.network.client.instruction.InteractInterface
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Reactive action which picks up the type of ammo a bot is shooting, such as arrows or bolts, that landed within [radius] tiles
 * and wields it again. Only when the bot is idle, so never in the middle of a fight or a journey.
 * Ammo that can't be reached is given up on after a few attempts.
 * [own] leaves ammo nobody owns where it lies, such as a team's stock laid out on a Stealing Creation table.
 */
data class BotPickupAmmo(val radius: Int = 8, val condition: Condition? = null, val own: Boolean = false) : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val player = bot.player
        val tick = GameLoop.tick
        if (player.dead || bot.mode !is EmptyMode || player.attackers.isNotEmpty() || tick - player[COOLDOWN, 0] < RETRY_TICKS) {
            return null
        }
        val ammo = player.equipped(EquipSlot.Ammo)
        if (ammo.isEmpty() || (condition != null && !condition.check(player))) {
            return null
        }
        // Picked up ammo lands in the inventory
        val slot = player.inventory.indexOf(ammo.id)
        if (slot != -1) {
            val option = ammo.def.options.indexOf("Wield")
            if (option != -1 && world.execute(player, InteractInterface(149, 0, ammo.def.id, slot, option))) {
                player[COOLDOWN] = tick
            }
            return null
        }
        if (!FloorItems.any(player.tile, radius, ammo.id)) {
            return null
        }
        val ignored: MutableMap<Int, Int> = player.getOrPut(IGNORED) { mutableMapOf() }
        ignored.values.removeIf { it <= tick }
        for (tile in Spiral.spiral(player.tile, radius)) {
            for (item in FloorItems.at(tile)) {
                // With [own] nothing but what the bot shot itself is taken, not ammo that's been left lying for anyone
                if (item.id != ammo.id || (item.owner != null && item.owner != player.name) || (own && item.owner == null) || ignored.containsKey(tile.id)) {
                    continue
                }
                val option = item.def.floorOptions.indexOf("Take")
                if (option == -1 || !world.execute(player, InteractFloorItem(item.def.id, tile.x, tile.y, option))) {
                    continue
                }
                player[COOLDOWN] = tick
                val attempts = if (player[LAST_TILE, -1] == tile.id) player[ATTEMPTS, 0] + 1 else 1
                player[LAST_TILE] = tile.id
                player[ATTEMPTS] = attempts
                if (attempts >= MAX_ATTEMPTS) {
                    ignored[tile.id] = tick + IGNORE_TICKS
                    player.clear(ATTEMPTS)
                }
                return null
            }
        }
        return null
    }

    companion object {
        private const val COOLDOWN = "pickup_ammo_tick"
        private const val IGNORED = "pickup_ammo_ignored"
        private const val LAST_TILE = "pickup_ammo_tile"
        private const val ATTEMPTS = "pickup_ammo_attempts"
        private const val RETRY_TICKS = 3
        private const val MAX_ATTEMPTS = 3
        private const val IGNORE_TICKS = 300
    }
}

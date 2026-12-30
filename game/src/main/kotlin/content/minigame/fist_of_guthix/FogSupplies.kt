package content.minigame.fist_of_guthix

import content.entity.player.inv.item.addOrDrop
import content.social.trade.offer
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItem
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * What players are given for a match and what they can't bring themselves
 */
class FogSupplies : Script {

    init {
        consumable("bandages_fist_of_guthix") {
            fogMatch != null
        }
    }

    companion object {
        private val supplies = listOf(
            Item("bandages_fist_of_guthix", 5),
            Item("catalytic_rune", 300),
            Item("elemental_rune", 1000),
            Item("tele_orb"),
        )

        // From the empty stone to a full one
        private val stones = listOf("stone_of_power_5", "stone_of_power_4", "stone_of_power_3", "stone_of_power_2", "stone_of_power")

        fun stone(charges: Int): String = stones[(charges / 1000).coerceAtMost(stones.lastIndex)]

        fun hasStone(player: Player): Boolean = player.inventory.items.any { it.id in stones } || player.equipment.items.any { it.id in stones }

        fun give(player: Player): Boolean {
            remove(player)
            player.inventory.transaction {
                for (item in supplies) {
                    add(item.id, item.amount)
                }
            }
            return player.inventory.transaction.error == TransactionError.None
        }

        fun remove(player: Player) {
            for (inventory in carried(player)) {
                for (item in supplies) {
                    inventory.removeToLimit(item.id, Int.MAX_VALUE)
                }
            }
            removeStone(player)
        }

        fun removeStone(player: Player) {
            for (inventory in carried(player)) {
                for (stone in stones) {
                    inventory.removeToLimit(stone, inventory.size)
                }
            }
        }

        /**
         * Everywhere items could be kept through a match, including those left in the price checker
         */
        private fun carried(player: Player) = listOf(player.inventory, player.equipment, player.beastOfBurden, player.offer)

        /**
         * The first item [player] has that isn't allowed in the arena
         */
        fun forbidden(player: Player): Item? = carried(player).flatMap { it.items.asList() }.firstOrNull { it.isNotEmpty() && forbidden(it) }

        /**
         * Only items that are of use in combat, but no food, potions or runes.
         */
        private fun forbidden(item: Item): Boolean {
            val def = item.def
            val id = item.id
            return when {
                id == "fist_of_guthix_token" -> false
                def.noted || id.endsWith("_afro") -> true
                "Eat" in def.options || "Drink" in def.options -> true
                def["slot", EquipSlot.None] != EquipSlot.None -> false
                // Familiars and their scrolls can be used
                else -> "Summon" !in def.options && !(id.endsWith("_scroll") && def.contains("use_experience"))
            }
        }

        /**
         * Gives back ammunition left lying around the arena
         */
        fun returnAmmo(player: Player) {
            val dropped = mutableListOf<FloorItem>()
            for (zone in Areas["fist_of_guthix_arena"].toZones(0)) {
                for (items in FloorItems.at(zone)) {
                    items.filterTo(dropped) { it.owner == player.name }
                }
            }
            for (item in dropped) {
                // Supplies end up on the floor when a familiar carrying them leaves
                if (!FloorItems.remove(item) || supplies.any { it.id == item.id }) {
                    continue
                }
                val worn = player.equipment[EquipSlot.Ammo.index]
                if (worn.id == item.id && player.equipment.add(item.id, item.amount)) {
                    continue
                }
                player.addOrDrop(item.id, item.amount)
            }
        }
    }
}

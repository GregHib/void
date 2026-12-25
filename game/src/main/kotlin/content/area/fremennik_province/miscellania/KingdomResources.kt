package content.area.fremennik_province.miscellania

import content.entity.player.bank.bank
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.queue.queue

/**
 * Delivers what the subjects have gathered to the regent's bank.
 */
class KingdomResources : Script {

    init {
        interfaceOpened("kingdom_resources") {
            interfaceOptions.send("kingdom_resources", "items")
            interfaceOptions.unlockAll("kingdom_resources", "items", inventories.inventory("misc_resources_collected").indices)
            sendInventory("misc_resources_collected")
        }

        // Only for display, otherwise the copy would be saved with the account
        playerDespawn {
            inventories.clear("misc_resources_collected")
        }

        interfaceClosed("kingdom_resources") {
            inventories.clear("misc_resources_collected")
            queue("kingdom_delivery") {
                npc<Neutral>("advisor_ghrim_2", "I shall tell your subjects to deliver your resources to your bank right away, Your Royal Highness.")
                manage()
            }
        }
    }

    companion object {

        suspend fun Player.manage() {
            npc<Neutral>("advisor_ghrim_2", "This is how your subjects are distributing their effort.")
            open("kingdom_management")
        }

        /**
         * Whether there's enough work done to give at least one resource
         */
        fun hasResources(player: Player): Boolean {
            Kingdom.update(player)
            return resources(player).any { quantity(player, it) > 0 }
        }

        suspend fun Player.nothingCollected() {
            npc<Neutral>("advisor_ghrim_2", "I'm afraid your subjects have not collected anything.")
        }

        suspend fun Player.collectResources() {
            val points = get("kingdom_points", 0)
            val items = gather(this)
            if (items.isEmpty()) {
                // Too little work to give a whole fish or log of each type
                nothingCollected()
                return
            }
            val needed = items.keys.count { !bank.contains(it) } - bank.spaces
            if (needed > 0) {
                npc<Neutral>("advisor_ghrim_2", "I'm afraid you will need $needed more free ${if (needed == 1) "space" else "spaces"} in your bank to hold all the items your subjects have collected.")
                return
            }
            npc<Neutral>("advisor_ghrim_2", "Here is a list of what your subjects have collected.")
            // Banked before it's shown so closing the list can't lose any of it
            bank.transaction {
                for ((item, amount) in items) {
                    add(item, amount)
                }
            }
            if (bank.transaction.error != TransactionError.None) {
                return
            }
            set("kingdom_points", get("kingdom_points", 0) - points)
            val shown = inventories.inventory("misc_resources_collected")
            shown.clear()
            shown.transaction {
                for ((item, amount) in items.entries.take(shown.size)) {
                    add(item, amount)
                }
            }
            open("kingdom_resources")
        }

        /**
         * Only the points are remembered so all of them go to the jobs subjects have when collecting.
         */
        private fun resources(player: Player): List<RowDefinition> = listOf(
            "maple",
            "coal",
            if (player["kingdom_fishing_cooked", false]) "cooked_fish" else "raw_fish",
            if (player["kingdom_herbs_flax", false]) "flax" else "herbs",
            player["kingdom_hardwood_type", "mahogany"],
            "seeds",
        ).map { Rows.get("kingdom_resources.$it") }

        private fun quantity(player: Player, resource: RowDefinition): Int {
            val job = resource.string("job")
            if (Tables.bool("kingdom_jobs.$job.etceteria") && !Kingdom.etceteria(player)) {
                return 0
            }
            return player["kingdom_$job", 0] * resource.int("rate") * player["kingdom_points", 0] / 2048
        }

        private fun gather(player: Player): Map<String, Int> {
            val gathered = linkedMapOf<String, Int>()
            for (resource in resources(player)) {
                val quantity = quantity(player, resource)
                if (quantity == 0) {
                    continue
                }
                val table = resource.stringOrNull("table")
                if (table != null) {
                    roll(player, table, quantity, gathered)
                } else {
                    val percent = resource.intList("percent")
                    for ((index, item) in resource.itemList("items").withIndex()) {
                        val amount = quantity * percent[index] / 100
                        if (amount > 0) {
                            gathered.merge(item, amount, Int::plus)
                        }
                    }
                }
                roll(player, resource.string("bonus"), (quantity + resource.int("bonus_offset")) / resource.int("bonus_every"), gathered)
            }
            return gathered
        }

        private fun roll(player: Player, table: String, rolls: Int, gathered: MutableMap<String, Int>) {
            val drops = get<DropTables>().getValue(table)
            repeat(rolls) {
                val item = drops.roll(player = player).firstOrNull()?.toItem() ?: return@repeat
                // Only one clue scroll can be owned at a time
                if (item.isEmpty() || item.id.startsWith("clue_scroll") && gathered.containsKey(item.id)) {
                    return@repeat
                }
                gathered.merge(item.id, item.amount, Int::plus)
            }
        }
    }
}

package content.activity.treasure_trails

import content.activity.treasure_trails.ClueScroll.Companion.clueTier
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendInventoryItems
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InventoryDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTable
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * The treasure at the end of a trail.
 * https://runescape.wiki/w/Treasure_Trails#Rewards
 */
class ClueCaskets(private val drops: DropTables, private val inventories: InventoryDefinitions) : Script {

    init {
        itemOption("Open", "casket_easy*,casket_medium*,casket_hard*,casket_elite") { (item, slot) ->
            if (contains("house_owner")) {
                message("You cannot open a casket or solve a clue in this area.")
                return@itemOption
            }
            if (inventory.remove(slot, item.id)) {
                reward(this, clueTier(item.id))
            }
        }

        interfaceOption("Close", "clue_reward:close") {
            closeMenu()
        }
    }

    private fun reward(player: Player, tier: String) {
        val rewards = roll(player, tier)
        for (item in rewards) {
            player.addOrDrop(item.id, item.amount)
        }
        val shown = rewards.groupBy { it.id }.map { (id, items) -> Item(id, items.sumOf { it.amount }) }
        player.open("clue_reward")
        player.sendInventoryItems(
            inventory = inventories.get("trail_rewardinv").id,
            size = REWARD_SLOTS,
            items = IntArray(REWARD_SLOTS * 2) { index ->
                val item = shown.getOrNull(index % REWARD_SLOTS)
                if (index < REWARD_SLOTS) item?.def?.id ?: -1 else item?.amount ?: 0
            },
            primary = false,
        )
        player.jingle("teasure_trail_complete")
        player.message("Well done! You've completed the Treasure Trail.")
    }

    /**
     * The last reward is always a treasure trail item when none of the others were.
     */
    private fun roll(player: Player, tier: String): List<Item> {
        val ordinary = items(drops.getValue("${tier}_casket_common"))
        val rolls = Tables.intRange("clue_tiers.$tier.rewards").random(random)
        val rewards = MutableList(rolls) { roll(player, drops.getValue("${tier}_casket")) }
        if (rewards.all { reward -> reward.all { it.id in ordinary } }) {
            rewards[rolls - 1] = roll(player, drops.getValue("${tier}_casket_shared"))
        }
        return rewards.flatten().map { it.toItem() }
    }

    /**
     * Rolls again when the reward is one the player can't have another of.
     */
    private fun roll(player: Player, table: DropTable): List<ItemDrop> = generateSequence { table.roll(player = player) }.first { it.isNotEmpty() }

    private fun items(table: DropTable): Set<String> = table.drops.flatMapTo(mutableSetOf()) { if (it is DropTable) items(it) else setOf((it as ItemDrop).id) }

    private companion object {
        private const val REWARD_SLOTS = 9
    }
}

package content.activity.treasure_trails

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
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * The treasure at the end of a trail.
 * https://runescape.wiki/w/Treasure_Trails#Rewards
 */
class ClueCaskets(private val trail: TreasureTrail, private val drops: DropTables, private val inventories: InventoryDefinitions) : Script {

    init {
        itemOption("Open", "casket_easy*,casket_medium*,casket_hard*,casket_elite") { (item, slot) ->
            if (contains("house_owner")) {
                message("You cannot open a casket or solve a clue in this area.")
                return@itemOption
            }
            if (inventory.remove(slot, item.id)) {
                reward(this, trail.tier(item.id))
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
        player.open("clue_reward")
        player.sendInventoryItems(
            inventory = inventories.get("trail_rewardinv").id,
            size = REWARD_SLOTS,
            items = IntArray(REWARD_SLOTS * 2) { index ->
                val item = rewards.getOrNull(index % REWARD_SLOTS)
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
        val ordinary = drops.getValue("${tier}_casket_common").drops.map { (it as ItemDrop).id }
        val rolls = Tables.intRange("clue_tiers.$tier.rewards").random(random)
        val rewards = List(rolls) { drops.getValue("${tier}_casket").roll(player = player).single() }
        if (rewards.any { it.id !in ordinary }) {
            return rewards.map { it.toItem() }
        }
        return (rewards.dropLast(1) + drops.getValue("casket_shared").roll(player = player)).map { it.toItem() }
    }

    private companion object {
        private const val REWARD_SLOTS = 9
    }
}

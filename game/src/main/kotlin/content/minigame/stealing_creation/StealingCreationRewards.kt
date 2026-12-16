package content.minigame.stealing_creation

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge

/**
 * Spending reward points earned in games on sacred clay tools and equipment
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Rewards
 */
class StealingCreationRewards : Script {

    init {
        interfaceOpened("stealing_creation_rewards") { id ->
            clear("stealing_creation_reward")
            set("stealing_creation_shop_points", get("stealing_creation_reward_points", 0))
            for (reward in rewards) {
                interfaces.sendText(id, "${reward}_cost", "${Rows.get("stealing_creation_rewards.$reward").int("cost")}<br>points")
                interfaces.sendVisibility(id, "${reward}_selected", false)
            }
        }

        interfaceOption("Select-reward", "stealing_creation_rewards:*") {
            val reward = it.component
            set("stealing_creation_reward", reward)
            for (other in rewards) {
                interfaces.sendVisibility("stealing_creation_rewards", "${other}_selected", other == reward)
            }
        }

        interfaceOption("Purchase-reward", "stealing_creation_rewards:purchase") {
            purchase()
        }

        interfaceOption("Purchase-reward", "stealing_creation_rewards:recharge") {
            recharge()
        }
    }

    private fun Player.purchase() {
        val reward = selected() ?: return
        val row = Rows.get("stealing_creation_rewards.$reward")
        val cost = row.int("cost")
        if (!afford(cost)) {
            return
        }
        val item = row.item("item")
        val added = inventory.transaction {
            val index = inventory.freeIndex()
            add(item)
            setCharge(index, ItemDefinitions.get(item)["charges", 1])
        }
        if (!added) {
            message("You don't have enough inventory space.")
            return
        }
        spend(cost)
        message("You purchase the reward item; some points have been deducted from your total.")
    }

    /**
     * Restores the first carried form of the selected reward which has used some charge
     */
    private fun Player.recharge() {
        val reward = selected() ?: return
        val forms = Rows.get("stealing_creation_rewards.$reward").itemList("forms")
        val transforms = "sacred_clay_transforms_${reward.removePrefix("morphic_")}"
        val index = inventory.items.indexOfFirst { it.id in forms && (it.charges() < it.def["charges", 0] || get(transforms, 0) > 0) }
        if (index == -1) {
            message("You don't have a reward of that type which needs recharging.") // TODO proper message
            return
        }
        if (!afford(rechargeCost)) {
            return
        }
        inventory.transaction { setCharge(index, inventory[index].def["charges", 0]) }
        clear(transforms)
        spend(rechargeCost)
    }

    private fun Player.selected(): String? {
        val reward: String? = get("stealing_creation_reward")
        if (reward == null) {
            message("Select a reward first.") // TODO proper message
        }
        return reward
    }

    private fun Player.afford(cost: Int): Boolean {
        if (get("stealing_creation_reward_points", 0) < cost) {
            message("You don't have enough points for that reward.") // TODO proper message
            return false
        }
        return true
    }

    private fun Player.spend(cost: Int) {
        val points = get("stealing_creation_reward_points", 0) - cost
        set("stealing_creation_reward_points", points)
        set("stealing_creation_shop_points", points)
    }

    private val rechargeCost = 20

    private val rewards = listOf("volatile_tool", "morphic_tool", "morphic_body", "morphic_legs", "morphic_head", "morphic_weapon")
}

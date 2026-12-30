package content.area.misthalin.wizards_tower.runecrafting_guild

import content.entity.player.dialogue.type.intEntry
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class RunecraftingGuildRewards : Script {
    init {
        // https://youtu.be/01EWnc60K6o?t=510
        // message("You may only buy a maximum of 50 items at a time.")
        // message("You do not have enough tokens to buy that item.")
        interfaceOpened("rc_guild_rewards") {
            tab(Tab.Inventory)
            sendTokens()
        }

        interfaceClosed("rc_guild_rewards") {
            clear("gop_reward")
            clear("gop_reward_item")
            clear("gop_reward_amount")
        }

        interfaceOption("Buy 1", "rc_guild_rewards:*") {
            buy(it.component, 1)
        }

        interfaceOption("Buy X", "rc_guild_rewards:*") {
            var amount = intEntry("Enter amount:")
            if (amount > 50) {
                message("You may only buy a maximum of 50 items at a time.") // https://youtu.be/01EWnc60K6o?t=501
                amount = 50
            }
            buy(it.component, amount)
        }

        interfaceOption("Confirm", "rc_guild_rewards:confirm") {
            confirm()
        }
    }

    private fun Player.sendTokens() {
        interfaces.sendText("rc_guild_rewards", "token_text", "Tokens: ${inventory.count("runecrafting_guild_token")}")
    }

    private fun Player.confirm() {
        val amount = get("gop_reward_amount", 0)
        val reward = Rows.getOrNull("rc_guild_rewards.${get("gop_reward", "")}")
        if (reward == null || amount <= 0) {
            return
        }
        val cost = reward.int("cost")
        inventory.transaction {
            remove("runecrafting_guild_token", cost * amount)
            add(reward.item("item"), amount)
        }
        when (inventory.transaction.error) {
            is TransactionError.Deficient -> message("You do not have enough tokens to buy that item.")
            is TransactionError.Full -> inventoryFull()
            TransactionError.None -> {
                message("Your purchase has been added to your inventory.")
                sendTokens()
            }
            else -> {}
        }
    }

    private fun Player.buy(component: String, amount: Int) {
        val reward = Rows.getOrNull("rc_guild_rewards.$component")
        if (reward == null || amount <= 0) {
            return
        }
        val cost = reward.int("cost")
        val tokens = inventory.count("runecrafting_guild_token")
        if (cost * amount > tokens) {
            message("You do not have enough tokens to buy that item.") // https://youtu.be/01EWnc60K6o?t=512
            return
        }
        val def = ItemDefinitions.get(reward.item("item"))
        set("gop_reward", component)
        set("gop_reward_item", def.id)
        set("gop_reward_amount", amount)
        interfaces.sendText("rc_guild_rewards", "reward_text", "${def.name} ($amount)")
    }
}

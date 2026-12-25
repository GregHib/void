package content.minigame.castle_wars

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Lanthus : Script {

    private val tabs = listOf("armour", "consumables", "misc")

    init {
        npcOperate("Talk-to", "lanthus") {
            npc<Quiz>("Good day, how may I help you?")
            choice {
                place()
                trade()
                manual()
            }
        }

        npcOperate("Trade-with", "lanthus") {
            open("castle_wars_shop")
        }

        interfaceOpened("castle_wars_shop") {
            open("castle_wars_shopside")
        }

        interfaceRefresh("castle_wars_shopside") {
            interfaceOptions.send("castle_wars_shopside", "inventory")
            interfaceOptions.unlockAll("castle_wars_shopside", "inventory", 0 until 28)
        }

        interfaceClosed("castle_wars_shop") {
            close("castle_wars_shopside")
        }

        interfaceOption(id = "castle_wars_shop:*_tab") {
            val selected = it.component.removeSuffix("_tab")
            for (tab in tabs) {
                interfaces.sendVisibility("castle_wars_shop", tab, tab == selected)
            }
        }

        interfaceOption("Buy", "castle_wars_shop:*") {
            val reward = Tables.get("castle_wars_rewards").rows().firstOrNull { row -> row.rowId == it.component } ?: return@interfaceOption
            buy(reward)
        }

        interfaceOption("Examine", "castle_wars_shop:*") {
            val reward = Tables.get("castle_wars_rewards").rows().firstOrNull { row -> row.rowId == it.component } ?: return@interfaceOption
            for (item in reward.itemList("items")) {
                message(ItemDefinitions.get(item).getOrNull("examine") ?: continue, ChatType.ItemExamine)
            }
        }
    }

    private fun ChoiceOption.place() {
        option<Quiz>("What is this place?") {
            npc<Happy>("This is the great Castle Wars arena! Here you can fight for the glory of Saradomin or Zamorak.")
            choice {
                howDoIPlay()
                whatCanIWin()
                trade()
                manual()
            }
        }
    }

    private fun ChoiceOption.howDoIPlay() {
        option<Quiz>("Really, how do I do that?") {
            npc<Happy>("Easy, you just step through one of the three portals. To join Zamorak, pass through the red portal. To join Saradomin, pass through the blue portal. If you don't mind then pass through the green portal.")
            choice {
                rules()
                whatCanIWin()
                trade()
                manual()
            }
        }
    }

    private fun ChoiceOption.rules() {
        option<Quiz>("Are there any rules?") {
            npc<Happy>("Of course, there are always rules. Firstly you can't wear a cape as you enter the portal, you'll be given your team colours to wear while in the arena. You're also prohibited from taking non-combat related items in")
            npc<Happy>("with you. So you should only have equipment, potions, and runes on you. Secondly, attacking your own team or your team's defences isn't allowed. You don't want to be angering")
            npc<Happy>("your patron god, do you? Other than that, just have fun and enjoy it!")
            player<Quiz>("Great! Oh, how do I win the game?")
            npc<Happy>("The aim is to get into your opponents' castle and take their team standard. Then bring that back and capture it on your team's standard.")
            choice {
                howDoIPlay()
                whatCanIWin()
                trade()
                manual()
            }
        }
    }

    private fun ChoiceOption.whatCanIWin() {
        option<Quiz>("What can I win?") {
            npc<Happy>("Players on the winning team will receive 2 Castle Wars Tickets which you can trade back to me for other items. In the event of a draw every player will get 1 ticket.")
            choice {
                rules()
                trade()
                manual()
            }
        }
    }

    private fun ChoiceOption.manual() {
        option<Quiz>("Do you have a manual? I'd like to learn how to play!") {
            addOrDrop("castle_wars_manual")
            npc<Happy>("Sure, here you go.")
        }
    }

    private fun ChoiceOption.trade() {
        option("What do you have for trade?") {
            open("castle_wars_shop")
        }
    }

    private fun Player.buy(reward: RowDefinition) {
        val items = reward.itemList("items")
        val cape = items.first().removePrefix("castle_wars_").removeSuffix("_cape")
        if (items.first().startsWith("castle_wars_") && items.first().endsWith("_cape") && !get("castle_wars_${cape}_cape_unlocked", false)) {
            message("You haven't unlocked this cape yet.")
            return
        }
        val cost = EnumDefinitions.int("castle_wars_ticket_prices", items.first())
        // Ammo is sold as a refill up to a maximum amount rather than a fixed quantity
        val topUp = reward.int("top_up")
        val amount = if (topUp > 0) topUp - inventory.count(items.single()) else 1
        if (amount <= 0) {
            message("You can't carry any more of those.")
            return
        }
        if (cost > 0 && inventory.count("castle_wars_ticket_gold") < cost) {
            // https://youtu.be/y5CsLeDx4MU?t=2844
            message("You don't have enough tickets to buy this item.")
            return
        }
        inventory.transaction {
            if (cost > 0) {
                remove("castle_wars_ticket_gold", cost)
            }
            for (item in items) {
                add(item, amount)
            }
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                // TODO https://youtu.be/y5CsLeDx4MU?t=2870 item("cape", "You bought a Castle Wars kills cape.")
                // TODO https://youtu.be/BpU1PHc7fDU?t=15 item("cape", "You bought Castle Wars professional cape.")
                message(EnumDefinitions.string("castle_wars_purchase_messages", items.first()))
                AuditLog.event(this, "castle_wars_reward", reward.rowId, cost)
            }
            is TransactionError.Full -> message("You don't have enough inventory space.")
            else -> return
        }
    }
}

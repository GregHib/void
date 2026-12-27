package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.dialogue.type.intEntry
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.timer.Timer

/**
 * The officers' reward shops (interface 41) sell a quest kit, a locator and a uniform for reward credits and buy
 * them back from the panel beside it (interface 881).
 * The client lists the stock of the enum in varc 875 on both whenever the inventory is sent (clientscript 2480), a
 * click gives the item's position in that enum.
 * The selling and refusal lines are from footage of 2012 and December 2018.
 */
class RewardShop : Script {

    init {
        interfaceOpened("mobilising_armies_reward_shop") { id ->
            val officer: String = get("mobilising_armies_officer") ?: return@interfaceOpened
            val stock = EnumDefinitions.get(Tables.string("mobilising_armies_officers.$officer.stock"))
            set("mobilising_armies_shop_enum", stock.id)
            interfaces.sendText(id, "shop_title", "${NPCDefinitions.get(officer).name}'s reward shop")
            interfaceOptions.unlockAll(id, "main_stock", 0 until stock.length)
            open("mobilising_armies_shop_side")
        }

        interfaceClosed("mobilising_armies_reward_shop") {
            close("mobilising_armies_shop_side")
        }

        interfaceOpened("mobilising_armies_shop_side") { id ->
            tab(Tab.Inventory)
            interfaceOptions.unlockAll(id, "inventory_layer", 0 until 8)
            softTimers.start("mobilising_armies_shop_load")
        }

        interfaceClosed("mobilising_armies_shop_side") {
            open("inventory")
        }

        timerStart("mobilising_armies_shop_load") { 1 }

        timerTick("mobilising_armies_shop_load") {
            // The stock is drawn when the inventory arrives, which has to be after the client has applied varc 875
            sendInventory(inventory)
            Timer.CANCEL
        }

        interfaceOption("Value", "mobilising_armies_reward_shop:main_stock") {
            val item = stock(it.itemSlot) ?: return@interfaceOption
            message("${ItemDefinitions.get(item).name}: costs ${price(item).toDigitGroupString()} reward credits.")
        }

        interfaceOption("Buy 1", "mobilising_armies_reward_shop:main_stock") {
            buy(stock(it.itemSlot) ?: return@interfaceOption)
        }

        interfaceOption("Examine", "mobilising_armies_reward_shop:main_stock,mobilising_armies_shop_side:inventory_layer") {
            val item = stock(it.itemSlot) ?: return@interfaceOption
            message(ItemDefinitions.get(item).getOrNull("examine") ?: return@interfaceOption)
        }

        interfaceOption("Value", "mobilising_armies_shop_side:inventory_layer") {
            val item = stock(it.itemSlot) ?: return@interfaceOption
            message("${ItemDefinitions.get(item).name}: sells for ${sellPrice(item).toDigitGroupString()} reward credits.")
        }

        interfaceOption("Sell 1", "mobilising_armies_shop_side:inventory_layer") {
            sell(stock(it.itemSlot) ?: return@interfaceOption, 1)
        }

        interfaceOption("Sell X", "mobilising_armies_shop_side:inventory_layer") {
            val item = stock(it.itemSlot) ?: return@interfaceOption
            sell(item, intEntry("Enter amount:"))
        }
    }

    /**
     * The item at [slot] of the open shop's stock
     */
    private fun Player.stock(slot: Int): String? {
        val officer: String = get("mobilising_armies_officer") ?: return null
        val stock = EnumDefinitions.get(Tables.string("mobilising_armies_officers.$officer.stock"))
        if (slot !in 0 until stock.length) {
            return null
        }
        return ItemDefinitions.get(stock.int(slot)).stringId
    }

    private fun price(item: String): Int = ItemDefinitions.get(item)["mobilising_armies_reward_credits_cost", 0]

    private fun type(item: String) = when {
        item.startsWith("quest_kit") -> "quest_kit"
        item.endsWith("_locator") -> "locator"
        else -> "uniform"
    }

    private fun sellPrice(item: String): Int = price(item) / 100 * Tables.int("mobilising_armies_sell_back.${type(item)}.percent")

    private fun Player.buy(item: String) {
        val cost = price(item)
        if (get("mobilising_armies_reward_credits", 0) < cost) {
            message("You don't have enough reward credits to purchase that.")
            return
        }
        val type = type(item)
        if (type != "uniform" && ownsAnother(type)) {
            return
        }
        if (!inventory.add(item)) {
            inventoryFull()
            return
        }
        dec("mobilising_armies_reward_credits", cost)
        when (type) {
            "locator" -> MobilisingArmiesRewards.rechargeLocator(this)
            "quest_kit" -> MobilisingArmiesRewards.refillQuestKit(this)
        }
    }

    /**
     * Only one locator and one quest kit may be owned
     * https://runescape.wiki/w/Inferior_locator?oldid=3724649
     */
    private fun Player.ownsAnother(type: String): Boolean {
        val items = Tables.get(if (type == "locator") "mobilising_armies_locators" else "mobilising_armies_quest_kits").rows().map { it.rowId }
        val carried = items.any { carriesItem(it) }
        if (!carried && items.none { bank.contains(it) }) {
            return false
        }
        when {
            type == "quest_kit" -> message("You may only have one quest kit or locator at a time.")
            carried -> message("You already own a locator of that type, to recharge it, take your army out on a mission.")
            else -> message("You've already got a locator in the bank; you can't own more than one locator at a time.")
        }
        return true
    }

    private fun Player.sell(item: String, amount: Int) {
        val count = amount.coerceAtMost(inventory.count(item))
        if (count <= 0 || !inventory.remove(item, count)) {
            return
        }
        val credits = sellPrice(item) * count
        inc("mobilising_armies_reward_credits", credits)
        message("You sell the item for ${credits.toDigitGroupString()} reward credits.")
        if (type(item) == "quest_kit") {
            clear("mobilising_armies_quest_kit_items")
        }
    }
}

package content.bot.behaviour.loadout

import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.SetCharge.setCharge
import world.gregs.voidps.engine.inv.transact.operation.TransactionOperation

/*
 * Items which hold their charges in their amount are given to bots fully charged,
 * otherwise an amount of one leaves them with a single charge which breaks on first use.
 */

/**
 * An item to hand to a bot, fully charged if it's chargeable otherwise [amount] of it
 */
fun botItem(id: String, amount: Int): Item {
    val definition = ItemDefinitions.get(id)
    if (ItemDefinitions.chargeable(definition)) {
        return Item(id, definition["charges", 1])
    }
    return Item(id, amount)
}

/**
 * Add [amount] of [id], fully charging each one if it's chargeable
 */
fun TransactionOperation.addBotItem(id: String, amount: Int) {
    val definition = ItemDefinitions.get(id)
    val charges: Int = definition["charges", 0]
    if (!ItemDefinitions.chargeable(definition) || charges == 0 || inventory.stackable(id)) {
        add(id, amount)
        return
    }
    repeat(amount) {
        val index = add(id)
        if (index != -1) {
            setCharge(index, charges)
        }
    }
}

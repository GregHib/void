package content.minigame.tai_bwo_wannai_cleanup

import content.entity.player.bank.BankDeposit
import content.entity.player.dialogue.type.intEntry
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.sendInventory

/**
 * Rionasta sends items to the bank for 10 trading sticks each, every item in a stack is charged for.
 * https://runescape.wiki/w/Tai_Bwo_Wannai_Cleanup?oldid=3793145#Rionasta.27s_Parcel_Service
 */
class ParcelService : Script {

    init {
        interfaceOpened("tai_bwo_wannai_parcel") { id ->
            sendInventory(inventory)
            interfaceOptions.unlockAll(id, "inventory", 0 until 28)
        }

        interfaceOption(id = "tai_bwo_wannai_parcel:inventory") { (item, slot, option) ->
            val amount = when (option) {
                "Pack 1" -> 1
                "Pack 5" -> 5
                "Pack All" -> Int.MAX_VALUE
                "Pack X" -> intEntry("Enter amount:")
                "Examine" -> {
                    message(item.def.getOrNull("examine") ?: return@interfaceOption)
                    return@interfaceOption
                }
                "Value" -> {
                    message("It costs $FEE trading sticks to send each ${item.def.name.lowercase()}.") // TODO proper message
                    return@interfaceOption
                }
                else -> return@interfaceOption
            }
            send(item, slot, amount)
        }
    }

    private fun Player.send(item: Item, slot: Int, amount: Int) {
        if (item.id == "coins" || item.id == "trading_sticks") {
            message("Rionasta won't send currency to your bank.") // TODO proper message
            return
        }
        val affordable = inventory.count("trading_sticks") / FEE
        if (affordable == 0) {
            message("It costs at least $FEE trading sticks to use this service.") // TODO proper message
            return
        }
        val count = inventory.count(item.id)
        BankDeposit.deposit(this, inventory, item, minOf(amount, count, affordable), slot, check = false)
        val sent = count - inventory.count(item.id)
        if (sent > 0) {
            inventory.remove("trading_sticks", sent * FEE)
        }
    }

    private companion object {
        const val FEE = 10
    }
}

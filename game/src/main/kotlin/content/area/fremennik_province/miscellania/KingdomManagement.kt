package content.area.fremennik_province.miscellania

import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import kotlin.math.min

/**
 * Choosing which resources the subjects work on and filling the coffers.
 * The interface redraws itself (client script 1395) when any of its variables change.
 */
class KingdomManagement : Script {

    init {
        interfaceOpened("kingdom_management") {
            Kingdom.update(this)
            set("kingdom_idle", idle())
        }

        interfaceClosed("kingdom_management") {
            clear("kingdom_remote")
        }

        interfaceOption("Add", "kingdom_management:*_add") {
            assign(it.component.removeSuffix("_add"), 1)
        }

        interfaceOption("Remove", "kingdom_management:*_remove") {
            assign(it.component.removeSuffix("_remove"), -1)
        }

        interfaceOption("Cooked or raw fish?", "kingdom_management:cooked*") {
            set("kingdom_fishing_cooked", !get("kingdom_fishing_cooked", false))
        }

        interfaceOption("Mahogany, Teak or both?", "kingdom_management:type_*") {
            if (Kingdom.etceteria(this)) {
                set("kingdom_hardwood_type", it.component.removePrefix("type_").removeSuffix("_text"))
            }
        }

        interfaceOption("Herbs or Flax?", "kingdom_management:crop_*") {
            set("kingdom_herbs_flax", it.component.startsWith("crop_flax"))
        }

        interfaceOption("Deposit", "kingdom_management:deposit") {
            if (reachesCoffers()) {
                deposit()
                open("kingdom_management")
            }
        }

        interfaceOption("Withdraw", "kingdom_management:withdraw") {
            if (reachesCoffers()) {
                withdraw()
                open("kingdom_management")
            }
        }
    }

    private fun Player.idle(): Int {
        val etceteria = Kingdom.etceteria(this)
        val total = if (etceteria) 15 else 10
        return total - Tables.get("kingdom_jobs").rows()
            .filter { etceteria || !it.bool("etceteria") }
            .sumOf { get("kingdom_${it.rowId}", 0) }
    }

    private fun Player.assign(job: String, change: Int) {
        if (Tables.bool("kingdom_jobs.$job.etceteria") && !Kingdom.etceteria(this)) {
            return
        }
        val workers = get("kingdom_$job", 0) + change
        if (workers !in 0..MAX_WORKERS || (change > 0 && change > idle())) {
            return
        }
        set("kingdom_$job", workers)
        set("kingdom_idle", idle())
    }

    private fun Player.reachesCoffers(): Boolean {
        if (get("kingdom_remote", false)) {
            message("You need to visit Advisor Ghrim to reach the coffers.") // TODO proper message
            return false
        }
        return close("kingdom_management")
    }

    private suspend fun Player.deposit() {
        val coins = inventory.count("coins")
        if (coins == 0) {
            statement("You aren't carrying any coins.")
            return
        }
        val limit = Kingdom.cofferLimit(this)
        if (get("kingdom_coffers", 0) >= limit) {
            statement("The coffers can only hold ${limit.toDigitGroupString()} coins.")
            return
        }
        statement("You are carrying ${coins.toDigitGroupString()} coins.\nEnter an amount to deposit in the coffers.")
        val entered = intEntry("Enter amount:")
        Kingdom.update(this)
        val coffers = get("kingdom_coffers", 0)
        val amount = min(entered, min(limit - coffers, inventory.count("coins")))
        if (amount <= 0 || !inventory.remove("coins", amount)) {
            return
        }
        set("kingdom_coffers", coffers + amount)
        statement("Added ${amount.toDigitGroupString()} coins to the coffers.")
    }

    private suspend fun Player.withdraw() {
        val held = get("kingdom_coffers", 0)
        if (held == 0) {
            statement("There are no coins to withdraw.")
            return
        }
        statement("The coffers contain ${held.toDigitGroupString()} coins.\nEnter an amount to withdraw from the coffers.")
        val entered = intEntry("Enter amount:")
        Kingdom.update(this)
        val coffers = get("kingdom_coffers", 0)
        val amount = min(entered, coffers)
        if (amount <= 0) {
            return
        }
        if (!inventory.add("coins", amount)) {
            inventoryFull()
            return
        }
        set("kingdom_coffers", coffers - amount)
        statement("Withdrew ${amount.toDigitGroupString()} coins.")
    }

    private companion object {
        private const val MAX_WORKERS = 10
    }
}

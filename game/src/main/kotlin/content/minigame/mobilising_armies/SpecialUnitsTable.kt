package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

/**
 * The special units tables sell up to five single-use special units (interface 654), the special unit contract lists
 * the ones owned (interface 845).
 * The client counts the quantities to buy itself (clientscripts 2518, 2519), they are mirrored here to know what to sell.
 */
class SpecialUnitsTable : Script {

    init {
        objectOperate("Use", "mobilising_armies_special_units_table*") {
            open("mobilising_armies_special_units")
        }

        interfaceOpened("mobilising_armies_special_units") {
            refresh()
        }

        interfaceOption("Add", "mobilising_armies_special_units:*_add") {
            val unit = it.component.removeSuffix("_add")
            if (owned() + buying() >= Tables.int("mobilising_armies_costs.special_unit_limit.amount")) {
                return@interfaceOption
            }
            inc("mobilising_armies_buy_$unit")
        }

        interfaceOption("Subtract", "mobilising_armies_special_units:*_subtract") {
            dec("mobilising_armies_buy_${it.component.removeSuffix("_subtract")}")
        }

        interfaceOption("Buy", "mobilising_armies_special_units:buy") {
            buy()
        }

        itemOption("View", "special_unit_contract") {
            for (unit in units()) {
                set("mobilising_armies_contract_$unit", get("mobilising_armies_$unit", 0))
            }
            open("mobilising_armies_special_unit_contract")
        }
    }

    private fun units(): List<String> = Tables.get("mobilising_armies_special_units").rows().map { it.stringId.substringAfterLast(".") }

    private fun Player.owned(): Int = units().sumOf { get("mobilising_armies_$it", 0) }

    private fun Player.buying(): Int = units().sumOf { get("mobilising_armies_buy_$it", 0) }

    private fun Player.refresh() {
        for (unit in units()) {
            clear("mobilising_armies_buy_$unit")
            // The client keeps its own count, which has to be reset too
            sendVariable("mobilising_armies_buy_$unit")
            set("mobilising_armies_owned_$unit", get("mobilising_armies_$unit", 0))
        }
    }

    private fun Player.buy() {
        val buying = buying()
        if (buying == 0) {
            return
        }
        if (owned() + buying > Tables.int("mobilising_armies_costs.special_unit_limit.amount")) {
            message("You can't have more than five special units.") // TODO proper message
            return
        }
        val cost = units().sumOf { get("mobilising_armies_buy_$it", 0) * Rows.get("mobilising_armies_special_units.$it").int("cost") }
        if (get("mobilising_armies_investment_credits", 0) < cost) {
            message("You don't have enough investment credits.") // TODO proper message
            return
        }
        // The contract only shows the units, they are counted in varbits
        if (!inventory.contains("special_unit_contract") && !bank.contains("special_unit_contract") && !inventory.add("special_unit_contract")) {
            inventoryFull()
            return
        }
        for (unit in units()) {
            inc("mobilising_armies_$unit", get("mobilising_armies_buy_$unit", 0))
        }
        dec("mobilising_armies_investment_credits", cost)
        refresh()
    }
}

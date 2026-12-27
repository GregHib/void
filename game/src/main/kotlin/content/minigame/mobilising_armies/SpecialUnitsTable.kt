package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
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
 * The client counts the quantities to buy itself (clientscripts 2518, 2519) and takes them from the varbits whenever
 * those are sent (clientscript 2516).
 */
class SpecialUnitsTable : Script {

    init {
        objectOperate("Use", "mobilising_armies_special_units_table*") {
            if (get("mobilising_armies_tutorial", 0) < MobilisingArmiesTutorial.SPECIAL_UNITS) {
                statement("You should continue working with Junior Cadet Mal first.") // TODO proper message
                return@objectOperate
            }
            val limit = Tables.int("mobilising_armies_costs.special_unit_limit.amount")
            if (owned() >= limit) {
                // Footage, December 2018
                statement("You already have contracted $limit special units.<br>You cannot have any more.")
                return@objectOperate
            }
            open("mobilising_armies_special_units")
        }

        interfaceOpened("mobilising_armies_special_units") {
            refresh()
        }

        interfaceOption("Add", "mobilising_armies_special_units:*_add") {
            val unit = it.component.removeSuffix("_add")
            if (owned() + buying() >= Tables.int("mobilising_armies_costs.special_unit_limit.amount")) {
                // Footage, 2012
                message("You may have a maximum of 5 special units.")
                return@interfaceOption
            }
            inc("mobilising_armies_buy_$unit")
        }

        interfaceOption("Subtract", "mobilising_armies_special_units:*_subtract") {
            dec("mobilising_armies_buy_${it.component.removeSuffix("_subtract")}")
        }

        interfaceOption("Buy", "mobilising_armies_special_units:buy") {
            if (buy() && get("mobilising_armies_tutorial", 0) == MobilisingArmiesTutorial.SPECIAL_UNITS) {
                // Footage, July 2009: the first purchase while Junior Cadet Mal waits to hear of it
                close("mobilising_armies_special_units")
                statement("Now, it's best to head back to Mal with that special unit scroll.")
            }
        }

        itemOption("View", "special_unit_contract") {
            for (unit in units()) {
                set("mobilising_armies_contract_$unit", get("mobilising_armies_$unit", 0))
                sendVariable("mobilising_armies_contract_$unit")
            }
            // The counts need a tick to arrive before the contract reads them (clientscript 2560)
            delay(1)
            open("mobilising_armies_special_unit_contract")
        }
    }

    private fun units(): List<String> = Tables.get("mobilising_armies_special_units").rows().map { it.stringId.substringAfterLast(".") }

    private fun Player.owned(): Int = units().sumOf { get("mobilising_armies_$it", 0) }

    private fun Player.buying(): Int = units().sumOf { get("mobilising_armies_buy_$it", 0) }

    private fun Player.refresh() {
        for (unit in units()) {
            // Sent even when unchanged to put the client's own count back to none
            clear("mobilising_armies_buy_$unit", refresh = false)
            sendVariable("mobilising_armies_buy_$unit")
            set("mobilising_armies_owned_$unit", get("mobilising_armies_$unit", 0))
            sendVariable("mobilising_armies_owned_$unit")
        }
    }

    /**
     * @return whether anything was bought
     */
    private fun Player.buy(): Boolean {
        val buying = buying()
        if (buying == 0) {
            message("You've not selected any quantities of special units. You must select at least 1.")
            return false
        }
        if (owned() + buying > Tables.int("mobilising_armies_costs.special_unit_limit.amount")) {
            message("You may have a maximum of 5 special units.")
            return false
        }
        val cost = units().sumOf { get("mobilising_armies_buy_$it", 0) * Rows.get("mobilising_armies_special_units.$it").int("cost") }
        if (get("mobilising_armies_investment_credits", 0) < cost) {
            message("You do not have enough investment credits to afford that. Speak to Junior Cadet Mal to manage your investments.")
            return false
        }
        // The contract only shows the units, they are counted in variables
        val held = inventory.contains("special_unit_contract") || bank.contains("special_unit_contract")
        if (!held && !inventory.add("special_unit_contract")) {
            inventoryFull()
            return false
        }
        for (unit in units()) {
            inc("mobilising_armies_$unit", get("mobilising_armies_buy_$unit", 0))
        }
        dec("mobilising_armies_investment_credits", cost)
        message("You've purchased a special unit contract. ${if (held) "Your contracts have been updated." else "It has been added to your inventory."}")
        refresh()
        return true
    }
}

package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.quest.closeTabs
import content.quest.openTabs
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * The dwarven, elven and goblin recruiters hire out squad contracts (interface 863) and change or resupply the ten
 * contracts a player holds (interface 292).
 * Squad Contract Management lists the inventory's contracts itself, each button press is mirrored in a varbit per
 * contract until the changes are applied (clientscripts 2569-2605).
 */
class Recruiters : Script {

    init {
        npcOperate("Talk-to", "dwarven_recruiter,elven_recruiter,goblin_recruiter") { (target) ->
            recruit(target)
        }

        npcOperate("Recruit", "dwarven_recruiter,elven_recruiter,goblin_recruiter") { (target) ->
            recruit(target)
        }

        interfaceOpened("mobilising_armies_squad_buy") {
            // TODO estimate: the quantity the screen opens with
            set("mobilising_armies_offer_value", 1)
            // The screen is only drawn when the class is transmitted
            sendVariable("mobilising_armies_recruit_class")
        }

        interfaceClosed("mobilising_armies_squad_buy") {
            clear("mobilising_armies_offer_value")
        }

        interfaceOption(id = "mobilising_armies_squad_buy:light") {
            set("mobilising_armies_recruit_class", "light")
            sendVariable("mobilising_armies_recruit_class")
        }

        interfaceOption(id = "mobilising_armies_squad_buy:heavy") {
            set("mobilising_armies_recruit_class", "heavy")
            sendVariable("mobilising_armies_recruit_class")
        }

        interfaceOption("Add", "mobilising_armies_squad_buy:add") {
            set("mobilising_armies_offer_value", (get("mobilising_armies_offer_value", 1) + 1).coerceAtMost(Tables.int("mobilising_armies_costs.squad_limit.amount")))
        }

        interfaceOption("Subtract", "mobilising_armies_squad_buy:subtract") {
            set("mobilising_armies_offer_value", (get("mobilising_armies_offer_value", 1) - 1).coerceAtLeast(1))
        }

        interfaceOption("Buy Squad", "mobilising_armies_squad_buy:buy") {
            hire(get("mobilising_armies_offer_value", 1))
        }

        itemOption("Read", "dwarf_squad_*,goblin_squad_*,elf_squad_*") {
            read(squad(it.item.id) ?: return@itemOption)
        }

        npcOperate("Manage", "dwarven_recruiter,elven_recruiter,goblin_recruiter") {
            if (get("mobilising_armies_tutorial", 0) < MobilisingArmiesTutorial.RECRUITER) {
                busy()
                return@npcOperate
            }
            open("mobilising_armies_squad_exchange")
        }

        interfaceOpened("mobilising_armies_squad_exchange") {
            resetChanges()
            set("mobilising_armies_squad_selected", 1)
            // Footage, 2009 and January 2011: only the social and music tabs are left beside it
            closeTabs(Tab.Options)
            tab(Tab.FriendsList)
        }

        interfaceClosed("mobilising_armies_squad_exchange") {
            openTabs(Tab.Options)
        }

        interfaceOption("Select", "mobilising_armies_squad_exchange:squad_*") {
            val squad = it.component.removePrefix("squad_").toInt()
            if (squad > contracts().size) {
                return@interfaceOption
            }
            set("mobilising_armies_squad_selected", squad)
        }

        interfaceOption(id = "mobilising_armies_squad_exchange:dwarf,mobilising_armies_squad_exchange:elf,mobilising_armies_squad_exchange:goblin") {
            val squad = get("mobilising_armies_squad_selected", 1)
            val row = selected(defeated = false) ?: return@interfaceOption
            set("mobilising_armies_squad_race_$squad", if (row.string("race") == it.component) "unchanged" else it.component)
        }

        interfaceOption(id = "mobilising_armies_squad_exchange:light,mobilising_armies_squad_exchange:heavy") {
            val squad = get("mobilising_armies_squad_selected", 1)
            val row = selected(defeated = false) ?: return@interfaceOption
            set("mobilising_armies_squad_class_$squad", row.string("class") != it.component)
        }

        interfaceOption(id = "mobilising_armies_squad_exchange:resupply") {
            val squad = get("mobilising_armies_squad_selected", 1)
            selected(defeated = true) ?: return@interfaceOption
            toggle("mobilising_armies_squad_resupply_$squad")
        }

        interfaceOption("Reset All", "mobilising_armies_squad_exchange:confirm_reset") {
            resetChanges()
        }

        interfaceOption("Resupply All", "mobilising_armies_squad_exchange:confirm_resupply_all") {
            for (squad in 1..contracts().size) {
                set("mobilising_armies_squad_resupply_$squad", true)
            }
            applyChanges(resupplyOnly = true)
        }

        interfaceOption("Apply Changes", "mobilising_armies_squad_exchange:confirm_apply") {
            applyChanges(resupplyOnly = false)
        }
    }

    /**
     * Talking to a recruiter opens Squad Recruitment like their Recruit option does. The first time, sent by Junior
     * Cadet Mal, the screen is explained (footage, July 2009).
     */
    private suspend fun Player.recruit(target: NPC) {
        val progress = get("mobilising_armies_tutorial", 0)
        if (progress < MobilisingArmiesTutorial.SQUADS) {
            busy()
            return
        }
        if (bank.items.any { squad(it.id)?.item("defeated") == it.id }) {
            // Footage, 2012
            statement("You'll have to resupply your defeated squads first. You have some in your bank.")
            return
        }
        val limit = Tables.int("mobilising_armies_costs.squad_limit.amount")
        if (contracts().size + bank.items.count { squad(it.id) != null } >= limit) {
            statement("You are only allowed $limit squad contracts, so you don't need any more.<br>You might want to check your bank or your follower's inventory.")
            return
        }
        val race = when (target.def(this).stringId) {
            "dwarven_recruiter" -> "dwarf"
            "elven_recruiter" -> "elf"
            else -> "goblin"
        }
        set("mobilising_armies_recruit_race", race)
        set("mobilising_armies_recruit_class", "light")
        if (progress > MobilisingArmiesTutorial.SQUADS) {
            open("mobilising_armies_squad_buy")
            return
        }
        player<Neutral>("I believe you can help me recruit some squads.")
        npc<Happy>("Definitely!")
        open("mobilising_armies_squad_buy")
        statement("This is the interface for recruiting squads. On the left-hand side and across the top of the interface you will find descriptions of the particular squad you are looking to buy.")
        // From the later transcript, in place of the page about squad levels filmed in July 2009
        statement("You can always swap your squads contracts for others, if you wish, by choosing the 'Manage' option on a recruiter.")
        statement("You'll be using your investment credit to buy squads. Talk to the recruiter again to recruit 10 of your own squads.")
        close("mobilising_armies_squad_buy")
        set("mobilising_armies_tutorial", MobilisingArmiesTutorial.RECRUITER)
        statement("You can now talk to the recruiter of your choice to buy 10 squads.")
    }

    private suspend fun Player.busy() {
        statement("You should continue working with Junior Cadet Mal first.") // TODO proper message
    }

    private fun Player.hire(quantity: Int) {
        val limit = Tables.int("mobilising_armies_costs.squad_limit.amount")
        if (quantity !in 1..limit) {
            return
        }
        val held = contracts().size + bank.items.count { squad(it.id) != null }
        if (held + quantity > limit) {
            message("You may only have $limit squad contracts total.")
            return
        }
        val cost = Tables.int("mobilising_armies_costs.hire.amount") * quantity
        if (get("mobilising_armies_investment_credits", 0) < cost) {
            message("You do not have enough investment credits to afford that. Speak to Junior Cadet Mal to manage your investments.")
            return
        }
        val race: String = get("mobilising_armies_recruit_race", "none")
        val type: String = get("mobilising_armies_recruit_class", "light")
        val row = Rows.getOrNull("mobilising_armies_squads.${race}_$type") ?: return
        if (!inventory.add(row.item("contract"), quantity)) {
            inventoryFull()
            return
        }
        dec("mobilising_armies_investment_credits", cost)
        message("You successfully purchased the squad contracts.")
    }

    /**
     * The squad contract takes its text and model from variables, which need a tick to arrive before it opens
     * (clientscript 2566)
     */
    private suspend fun Player.read(row: RowDefinition) {
        val race = Rows.get("mobilising_armies_races.${row.string("race")}")
        // TODO proper message: the contract's wording isn't recorded, these are the Squad Recruitment screen's lines
        set("mobilising_armies_contract_stats", "Race: ${race.string("name")}<br>Class: ${row.string("class").replaceFirstChar(Char::uppercase)}<br>Combat stat: ${row.int("combat")}<br>Life points: ${row.int("life_points")}<br>Discipline stat: ${row.int("discipline")}")
        set("mobilising_armies_contract_description", race.string("description"))
        set("mobilising_armies_contract_model", row.int("model"))
        for (variable in listOf("stats", "description", "model")) {
            sendVariable("mobilising_armies_contract_$variable")
        }
        delay(1)
        open("mobilising_armies_squad_contract")
    }

    /**
     * Inventory slots of the contracts held, in the order the client numbers them
     */
    private fun Player.contracts(): List<Int> = inventory.indices.filter { squad(inventory[it].id) != null }

    private fun squad(item: String): RowDefinition? = Tables.get("mobilising_armies_squads").rows().firstOrNull { it.item("contract") == item || it.item("defeated") == item }

    /**
     * The selected contract's squad, if it is [defeated] or not
     */
    private fun Player.selected(defeated: Boolean): RowDefinition? {
        val slot = contracts().getOrNull(get("mobilising_armies_squad_selected", 1) - 1) ?: return null
        val item = inventory[slot].id
        val row = squad(item) ?: return null
        if ((row.item("defeated") == item) != defeated) {
            return null
        }
        return row
    }

    private fun Player.resetChanges() {
        for (squad in 1..10) {
            clear("mobilising_armies_squad_race_$squad")
            clear("mobilising_armies_squad_class_$squad")
            clear("mobilising_armies_squad_resupply_$squad")
        }
    }

    /**
     * Changing a squad's race or class is free, only resupplying a defeated contract costs
     */
    private fun Player.applyChanges(resupplyOnly: Boolean) {
        val contracts = contracts()
        val resupplies = contracts.indices.count { index ->
            val item = inventory[contracts[index]].id
            get("mobilising_armies_squad_resupply_${index + 1}", false) && squad(item)?.item("defeated") == item
        }
        val cost = Tables.int("mobilising_armies_costs.resupply.amount") * resupplies
        if (get("mobilising_armies_investment_credits", 0) < cost) {
            // The screen says the same itself before it lets the click through (clientscript 2606)
            message("You do not have sufficient investment credits to ${if (resupplyOnly) "resupply all your squads" else "apply the selected changes"}.")
            return
        }
        for ((index, slot) in contracts.withIndex()) {
            val item = inventory[slot].id
            val row = squad(item) ?: continue
            val replacement = when {
                row.item("defeated") == item -> if (get("mobilising_armies_squad_resupply_${index + 1}", false)) row.item("contract") else item
                resupplyOnly -> item
                else -> changed(row, index + 1).item("contract")
            }
            if (replacement != item) {
                inventory.replace(slot, item, replacement)
            }
        }
        dec("mobilising_armies_investment_credits", cost)
        if (resupplyOnly) {
            message("You have re-supplied all your defeated squads.")
        }
        resetChanges()
        // The contract list is only read when the screen loads
        close("mobilising_armies_squad_exchange")
        open("mobilising_armies_squad_exchange")
    }

    private fun Player.changed(row: RowDefinition, squad: Int): RowDefinition {
        val picked: String = get("mobilising_armies_squad_race_$squad", "unchanged")
        val race = if (picked == "unchanged") row.string("race") else picked
        val swap = get("mobilising_armies_squad_class_$squad", false)
        val type = if ((row.string("class") == "light") != swap) "light" else "heavy"
        return Rows.get("mobilising_armies_squads.${race}_$type")
    }
}

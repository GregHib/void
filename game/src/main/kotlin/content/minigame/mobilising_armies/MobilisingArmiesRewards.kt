package content.minigame.mobilising_armies

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.cache.definition.data.EnumDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.carriesItem
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * Locators and quest kits from the officers' reward shops, both are restored by finishing a game.
 * A locator (interface 844) teleports to a place where the chosen resource is found for one of its 50 charges, the
 * client marks what the locator's tier in varc 827 reaches (clientscript 2490).
 * A quest kit (interface 842) holds one of each tool of its enum, varcs 857-874 say which are still inside
 * (clientscript 2568).
 */
class MobilisingArmiesRewards : Script {

    init {
        itemOption("Locate", "inferior_locator,poor_locator,good_locator,superior_locator", "*") {
            set("mobilising_armies_locator_display_charges", get("mobilising_armies_locator_charges", 0))
            set("mobilising_armies_locator_tier", Tables.int("mobilising_armies_locators.${it.item.id}.tier"))
            open("mobilising_armies_locator")
        }

        itemOption("Check-Charges", "inferior_locator,poor_locator,good_locator,superior_locator") {
            // Footage, December 2018
            statement("Number of charges left on your locator: ${get("mobilising_armies_locator_charges", 0)}.<br>You can replenish the charges by finishing a game of Mobilising Armies.")
        }

        interfaceOpened("mobilising_armies_locator") {
            softTimers.start("mobilising_armies_locator_refresh")
        }

        timerStart("mobilising_armies_locator_refresh") { 1 }

        timerTick("mobilising_armies_locator_refresh") {
            // The client applies variable changes after scripts, so the script that reads them follows a tick later
            sendScript("mobilising_armies_locator_refresh")
            Timer.CANCEL
        }

        interfaceOption("Select", "mobilising_armies_locator:*") {
            locate(it.component)
        }

        teleportLand("locator") {
            dec("mobilising_armies_locator_charges")
            message("The locator buzzes slightly in your hand.")
        }

        itemOption("Open", "quest_kit_basic,quest_kit_medium,quest_kit_advanced,quest_kit_elite") {
            set("mobilising_armies_quest_kit_open", it.item.id)
            open("mobilising_armies_quest_kit")
        }

        interfaceOpened("mobilising_armies_quest_kit") { id ->
            val contents = contents() ?: return@interfaceOpened
            interfaceOptions.unlockAll(id, "content", 0 until contents.length)
            open("mobilising_armies_quest_kit_side")
            sendContents()
        }

        interfaceClosed("mobilising_armies_quest_kit") {
            close("mobilising_armies_quest_kit_side")
        }

        interfaceOpened("mobilising_armies_quest_kit_side") { id ->
            tab(Tab.Inventory)
            interfaceOptions.send(id, "side_lay")
            interfaceOptions.unlockAll(id, "side_lay", 0 until 28)
            sendInventory(inventory)
        }

        timerStart("mobilising_armies_quest_kit_refresh") { 1 }

        timerTick("mobilising_armies_quest_kit_refresh") {
            sendScript("mobilising_armies_quest_kit_refresh")
            Timer.CANCEL
        }

        interfaceOption("Withdraw", "mobilising_armies_quest_kit:content") {
            withdraw(it.itemSlot)
        }

        interfaceOption("Examine", "mobilising_armies_quest_kit:content") {
            val contents = contents() ?: return@interfaceOption
            if (it.itemSlot !in 0 until contents.length) {
                return@interfaceOption
            }
            message(ItemDefinitions.get(contents.int(it.itemSlot)).getOrNull("examine") ?: return@interfaceOption)
        }

        interfaceOption("Store", "mobilising_armies_quest_kit_side:side_lay") {
            store(it.item)
        }
    }

    private suspend fun Player.locate(resource: String) {
        val spots = Rows.getOrNull("mobilising_armies_locator_spots.$resource") ?: return
        val locator = Tables.get("mobilising_armies_locators").rows().firstOrNull { carriesItem(it.rowId) } ?: return
        if (locator.int("tier") < spots.int("tier")) {
            message("You don't have a locator capable of locating that resource.")
            return
        }
        if (get("mobilising_armies_locator_charges", 0) <= 0) {
            message("Your locator has run out of charges. Take your army out on a mission to recharge it.") // TODO proper message
            return
        }
        if (spots.bool("dangerous")) {
            statement("Warning! There is a chance that the area may be dangerous.")
            if (choice(listOf("Travel anyway.", "I'll stay here.")) != 1) {
                return
            }
        }
        val chance = Tables.int("mobilising_armies_locator.fail_chance.amount")
        if (random.nextInt(chance) == chance - 1) {
            anim("mobilising_armies_locator_fail")
            message("The locator buzzes for a second, then emits a small puff of smoke. Oh dear.")
            return
        }
        // The charge is taken on landing, a teleport that is stopped uses none
        Teleport.teleport(this, spots.tileList("tiles").random(random), "locator", sound = false)
    }

    /**
     * The quest kit that is open, if it is still carried
     */
    private fun Player.kit(): String? = get<String>("mobilising_armies_quest_kit_open")?.takeIf { inventory.contains(it) }

    private fun Player.contents(): EnumDefinition? = EnumDefinitions.get(Tables.string("mobilising_armies_quest_kits.${kit() ?: return null}.contents"))

    private fun Player.sendContents() {
        val items = get("mobilising_armies_${kit()}_items", 0)
        for (slot in 0 until 18) {
            set("mobilising_armies_quest_kit_item_${slot + 1}", items and (1 shl slot) != 0)
            // The client has to be told about an item that is missing from the start as well
            sendVariable("mobilising_armies_quest_kit_item_${slot + 1}")
        }
        softTimers.start("mobilising_armies_quest_kit_refresh")
    }

    private fun Player.withdraw(slot: Int) {
        val contents = contents() ?: return
        val items = get("mobilising_armies_${kit()}_items", 0)
        if (slot !in 0 until contents.length) {
            return
        }
        if (items and (1 shl slot) == 0) {
            message("You've already taken that out of the kit.") // TODO proper message
            return
        }
        if (!inventory.add(ItemDefinitions.get(contents.int(slot)).stringId)) {
            inventoryFull()
            return
        }
        set("mobilising_armies_${kit()}_items", items and (1 shl slot).inv())
        sendContents()
    }

    private fun Player.store(item: Item) {
        val contents = contents() ?: return
        val items = get("mobilising_armies_${kit()}_items", 0)
        val slot = (0 until contents.length).firstOrNull { contents.int(it) == item.def.id && items and (1 shl it) == 0 }
        if (slot == null) {
            message("That item can't go in this quest kit.")
            return
        }
        if (!inventory.remove(item.id)) {
            return
        }
        set("mobilising_armies_${kit()}_items", items or (1 shl slot))
        sendContents()
    }

    companion object {
        /**
         * Restores the locator's charges, for when a game of Mobilising Armies is completed
         */
        fun rechargeLocator(player: Player) {
            player["mobilising_armies_locator_charges"] = Tables.int("mobilising_armies_locator.charges.amount")
        }

        /**
         * Puts back every item taken out of a quest kit, for when a game of Mobilising Armies is completed
         */
        fun refillQuestKit(player: Player) {
            for (kit in Tables.get("mobilising_armies_quest_kits").rows()) {
                if (player.ownsItem(kit.rowId)) {
                    player["mobilising_armies_${kit.rowId}_items"] = (1 shl EnumDefinitions.get(kit.string("contents")).length) - 1
                }
            }
        }
    }
}

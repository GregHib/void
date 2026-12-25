package content.area.misthalin.varrock.museum

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import content.quest.questCompleted
import net.pearx.kasechange.toLowerSpaceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Source: "Varrock Museum" and "Uncleaned find" pages of the RuneScape Wiki, January 2011
 */
class SpecimenCleaning(val drops: DropTables) : Script {

    init {
        objectOperate("Take", "vm_dig_site_specimen_rocks") {
            if (!questCompleted("the_dig_site")) {
                message("You need to have completed The Dig Site to help with the finds.") // TODO proper message
                return@objectOperate
            }
            if (!inventory.add("uncleaned_find")) {
                inventoryFull()
                return@objectOperate
            }
            anim("take")
        }

        itemOnObjectOperate("uncleaned_find", "vm_specimen_table") {
            clean()
        }

        objectOperate("Take", "vm_tools") {
            takeTool()
        }

        itemOnObjectOperate(FINDS.keys.joinToString(","), "vm_digsite_finds_*,vm_timeline_no_display") { (target, item) ->
            display(target, item.id)
        }

        itemOnObjectOperate("arrowheads_varrock_museum,old_chipped_vase,jewellery,${FINDS.keys.joinToString(",")}", "vm_storage_crate") { (_, item) ->
            store(item.id)
        }

        itemOnNPCOperate("*", "marius_giste,barnabus_hurma,caden_azro,thias_leacke,sinco_doar,tinse_torpe") { (target, item) ->
            talkWith(target)
            show(item.id)
        }

        objectOperate("Open", "vm_workmens_gate") { (target) ->
            if (!questCompleted("the_dig_site")) {
                message("You can't go through there, it's for Dig Site workmen only.")
                return@objectOperate
            }
            walkOverDelay(target.tile.addY(if (tile.y > target.tile.y) -1 else 1))
        }
    }

    private suspend fun Player.clean() {
        if (equipped(EquipSlot.Hands).id != "leather_gloves" || equipped(EquipSlot.Feet).id != "leather_boots") {
            message("You need to be wearing leather gloves and boots to clean the find.") // TODO proper message
            return
        }
        if (listOf("trowel", "rock_pick", "specimen_brush").any { !inventory.contains(it) }) {
            message("You need a trowel, rock pick and specimen brush to clean the find.") // TODO proper message
            return
        }
        anim("vm_clean_specimen") // TODO unknown
        delay(4)
        val find = drops.get("uncleaned_find")?.roll()?.firstOrNull()?.toItem()?.id
        if (find == null || find == "nothing") {
            inventory.remove("uncleaned_find")
            message("The find crumbles to dust in your hands - oops! Better not let the professionals see that one!")
            return
        }
        inventory.replace("uncleaned_find", find)
    }

    private suspend fun Player.takeTool() {
        choice("Which tool would you like?") {
            for (tool in listOf("trowel", "rock_pick", "specimen_brush", "leather_gloves", "leather_boots")) {
                val name = tool.toLowerSpaceCase()
                option(name.replaceFirstChar { it.uppercase() }) {
                    if (!inventory.add(tool)) {
                        message("You don't have enough space in your inventory.")
                        return@option
                    }
                    item(tool, "You take a ${if (name.startsWith("leather")) "pair of " else ""}$name from the rack.")
                }
            }
        }
    }

    private suspend fun Player.show(item: String) {
        val display = FINDS[item]
        when {
            item == "jewellery" -> {
                inventory.transaction {
                    remove("jewellery")
                    add("coins", 5)
                }
                npc<Happy>("Thank you! Here's 5 coins for it.") // TODO proper message
            }
            // TODO being taught how to enchant a ruby necklace
            item == "clean_necklace" -> npc<Happy>("A ruby necklace! With the right enchantment that would take you straight to the Dig Site.") // TODO proper message
            display == null -> npc<Neutral>("Thank you, but I don't need that.")
            get(display.second, false) -> npc<Neutral>("We've already got one of those on display. You can put it in the storage crates.") // TODO proper message
            else -> npc<Happy>("That's a great find! It should go in one of the display cases.") // TODO proper message
        }
    }

    private suspend fun Player.display(case: GameObject, item: String) {
        val (id, variable) = FINDS[item] ?: return
        if (!case.id.startsWith(id)) {
            message("That doesn't belong in this display case.") // TODO proper message
            return
        }
        if (get(variable, false)) {
            message("There's already one on display.") // TODO proper message
            return
        }
        if (!inventory.remove(item)) {
            return
        }
        set(variable, true)
        addKudos(10)
        item(item, "You add the find to the display.") // TODO proper message
    }

    private fun Player.store(item: String) {
        if (!inventory.remove(item)) {
            return
        }
        val reward = drops.get("museum_storage_crate")?.roll()?.firstOrNull()?.toItem() ?: return
        addOrDrop(reward.id, reward.amount)
        message("You put the find in the crate and take something in return.") // TODO proper message
    }

    private companion object {
        /**
         * Finds which are put on display, with their display case and its variable
         */
        val FINDS = mapOf(
            "old_symbol" to ("vm_digsite_finds_saradomin_symbol_old" to "vm_digsite_symbol_old"),
            "ancient_symbol" to ("vm_digsite_finds_saradomin_symbol_ancient" to "vm_digsite_symbol_anc"),
            "old_coin" to ("vm_digsite_finds_coin_saranthium" to "vm_digsite_coin_sara"),
            "ancient_coin" to ("vm_digsite_finds_coin_senntisten" to "vm_digsite_coin_senn"),
            "pottery" to ("vm_digsite_finds_pottery" to "vm_digsite_pottery"),
        )
    }
}

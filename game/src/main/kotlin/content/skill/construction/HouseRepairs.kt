package content.skill.construction

import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * Workshop repair furniture which anyone in the house can use to fix broken items, or break them beyond repair.
 * Armour stands also repair barrows equipment for less than Bob in Lumbridge charges.
 * https://runescape.wiki/w/Template:Barrows_repair?oldid=2783645
 */
class HouseRepairs(val dropTables: DropTables) : Script {
    private val anims = mapOf(
        "repair_bench" to "construction_build", // Guessed
        "whetstone" to "human_use_whetstone",
        "armour_stand" to "human_use_armour_stand",
    )
    private val repairTicks = 3 // Guessed
    private val brothers = setOf("ahrims", "dharoks", "guthans", "karils", "torags", "veracs")
    private val prices = mapOf(EquipSlot.Hat to 60000, EquipSlot.Chest to 90000, EquipSlot.Legs to 80000, EquipSlot.Weapon to 100000)

    init {
        val broken = Tables.get("house_repairs").rows().joinToString(",") { it.rowId }

        itemOnObjectOperate(broken, "repair_bench,whetstone,armour_stand") { (target, item, slot) ->
            repair(target.id, item, slot)
        }

        val barrows = Tables.get("repairable_items").rows().map { it.rowId }.filter { it.substringBefore("_") in brothers }

        itemOnObjectOperate(barrows.joinToString(","), "armour_stand") { (target, item, slot) ->
            restore(target.id, item, slot)
        }
    }

    private suspend fun Player.repair(furniture: String, item: Item, slot: Int) {
        val row = Rows.getOrNull("house_repairs.${item.id}") ?: return
        if (furniture !in Tables.objList("house_repairs.${item.id}.furniture")) {
            noInterest()
            return
        }
        anim(anims.getValue(furniture))
        delay(repairTicks)
        if (!Level.success(levels.get(row.skill("skill")), row.intRange("chance"))) {
            if (inventory.remove(slot, item.id)) {
                message("You accidentally break the ${item.def.name.lowercase()} beyond repair.") // TODO proper message
            }
            return
        }
        val repaired = dropTables.getValue("${item.id}_repair").roll().first().toItem()
        if (inventory.replace(slot, item.id, repaired.id)) {
            exp(row.skill("skill"), row.int("xp") / 10.0)
            message("You repair the ${item.def.name.lowercase()}.") // TODO proper message
        }
    }

    /**
     * Fully repairs barrows equipment for a price based on how far it has degraded, each Smithing level takes half a percent off.
     * https://runescape.wiki/w/Barrows_equipment?oldid=3807554
     */
    private suspend fun Player.restore(furniture: String, item: Item, slot: Int) {
        val repaired = Tables.itemOrNull("repairable_items.${item.id}.repaired") ?: return
        val full = prices[item.slot] ?: return
        // Equipment degrades in quarters named by the condition they start at, each with its own charges
        val quarters = (item.id.substringAfterLast("_").toIntOrNull() ?: 0) / 25
        val charges = item.def["charges", 1]
        val condition = if (quarters == 0) 0 else item.charges(this) + charges * (quarters - 1)
        val price = full * (charges * 4L - condition) / (charges * 4)
        val cost = (price * (200 - levels.get(Skill.Smithing)) / 200).toInt()
        statement("Repairing your ${item.def.name} will cost $cost coins.") // TODO proper message
        choice("Repair it?") {
            option("Yes") {
                if (inventory[slot] != item) {
                    return@option
                }
                inventory.transaction {
                    remove("coins", cost)
                    clear(slot)
                    add(repaired)
                }
                if (inventory.transaction.error == TransactionError.None) {
                    anim(anims.getValue(furniture))
                } else {
                    message("You don't have enough coins to repair that.") // TODO proper message
                }
            }
            option("No")
        }
    }
}

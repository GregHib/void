package content.skill.construction

import content.area.misthalin.lumbridge.Bob.Companion.repairPrice
import content.entity.player.dialogue.type.choice
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.inv.transact.Transaction
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.charge
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Workshop repair furniture which anyone in the house can use to fix broken items, or break them beyond repair.
 * Armour stands also repair degraded equipment for less than Bob in Lumbridge charges.
 * https://runescape.wiki/w/Template:Barrows_repair?oldid=2783645
 */
class HouseRepairs(val dropTables: DropTables) : Script {
    private val anims = mapOf(
        "repair_bench" to "construction_build", // Guessed
        "whetstone" to "human_use_whetstone",
        "armour_stand" to "human_use_armour_stand",
    )
    private val repairTicks = 3 // Guessed
    private val keyPrice = 50_000

    init {
        val broken = Tables.get("house_repairs").rows().joinToString(",") { it.rowId }

        itemOnObjectOperate(broken, "repair_bench,whetstone,armour_stand") { (target, item, slot) ->
            repair(target.id, item, slot)
        }

        val degraded = Tables.get("repairable_items").rows().joinToString(",") { it.rowId }

        itemOnObjectOperate(degraded, "armour_stand") { (target, item, slot) ->
            restore(target.id, item, slot)
        }

        itemOnObjectOperate("frozen_key", "armour_stand") { (target, item, slot) ->
            recharge(target.id, item, slot)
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
            // https://rsprox.net/download/2601
            val name = repaired.def.name.lowercase()
            message("You repair the ${item.def.name.lowercase().substringAfterLast(" ")} and find it is${name.an()} $name.")
        }
    }

    /**
     * Fully repairs degraded equipment for less than Bob the higher the players Smithing level
     */
    private suspend fun Player.restore(furniture: String, item: Item, slot: Int) {
        val repaired = Tables.itemOrNull("repairable_items.${item.id}.repaired") ?: return
        val cost = repairPrice(item, smithing = levels.get(Skill.Smithing))
        payFor(furniture, cost, item, slot) {
            clear(slot)
            add(repaired)
        }
    }

    /**
     * Each charge missing from a frozen key costs what Bob asks, less with a higher Smithing level.
     * How much less is guessed to be the same as other equipment
     * https://runescape.wiki/w/Frozen_key?oldid=4064243
     */
    private suspend fun Player.recharge(furniture: String, item: Item, slot: Int) {
        val missing = item.def["charges", 0] - inventory.charges(this, slot)
        if (missing <= 0) {
            // https://rsprox.net/download/2601
            message("That can't be repaired.")
            return
        }
        payFor(furniture, keyPrice * missing * (200 - levels.get(Skill.Smithing)) / 200, item, slot) {
            charge(this@recharge, slot, missing)
        }
    }

    /**
     * Offers to repair the [item] in [slot] for [cost] coins
     */
    private suspend fun Player.payFor(furniture: String, cost: Int, item: Item, slot: Int, repair: Transaction.() -> Unit) {
        // https://rsprox.net/download/2601
        choice("What would you like to do?") {
            option("Repair that item: ${cost.toDigitGroupString()} coins.") {
                if (inventory[slot] != item) {
                    return@option
                }
                inventory.transaction {
                    remove("coins", cost)
                    repair()
                }
                if (inventory.transaction.error == TransactionError.None) {
                    anim(anims.getValue(furniture))
                } else {
                    message("You don't have enough coins to repair that.") // TODO proper message
                }
            }
            option("Cancel.")
        }
    }
}

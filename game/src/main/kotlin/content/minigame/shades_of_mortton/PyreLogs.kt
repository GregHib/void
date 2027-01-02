package content.minigame.shades_of_mortton

import content.entity.player.dialogue.type.makeAmount
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.engine.queue.weakQueue

/**
 * Coating logs in sacred oil to make pyre logs, the doses can come from several vials
 */
class PyreLogs : Script {

    init {
        for (row in Tables.get("funeral_pyre_logs").rows()) {
            itemOnItem("sacred_oil_1,sacred_oil_2,sacred_oil_3,sacred_oil_4", row.item("logs")) { _, _ ->
                closeInterfaces()
                weakQueue("coat_pyre_logs") {
                    coat(row)
                }
            }
        }
    }

    private suspend fun Player.coat(row: RowDefinition) {
        if (!has(Skill.Firemaking, row.int("level"), message = true)) {
            return
        }
        val doses = inventory.items.sumOf { doses(it.id) }
        val maximum = minOf(inventory.count(row.item("logs")), doses / row.int("doses"))
        if (maximum == 0) {
            message("You need ${row.int("doses")} doses of sacred oil to coat these logs.") // TODO proper message
            return
        }
        val amount = if (maximum == 1) 1 else makeAmount(listOf(row.rowId), "Make", maximum).second
        repeat(amount) {
            if (!coatOne(row)) {
                return
            }
            exp(Skill.Firemaking, row.int("coat_xp").toDouble())
            pause(2)
        }
    }

    private fun Player.coatOne(row: RowDefinition): Boolean = inventory.transaction {
        remove(row.item("logs"))
        var needed = row.int("doses")
        for (index in inventory.indices) {
            val held = doses(inventory[index].id)
            if (held == 0 || needed == 0) {
                continue
            }
            val used = minOf(held, needed)
            replace(index, inventory[index].id, if (held == used) "vial" else "sacred_oil_${held - used}")
            needed -= used
        }
        if (needed > 0) {
            error = TransactionError.Deficient(needed)
        }
        add(row.rowId)
    }

    private fun doses(item: String) = if (item.startsWith("sacred_oil_")) item.removePrefix("sacred_oil_").toIntOrNull() ?: 0 else 0
}

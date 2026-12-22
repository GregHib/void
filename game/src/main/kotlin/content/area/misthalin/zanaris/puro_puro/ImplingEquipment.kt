package content.area.misthalin.zanaris.puro_puro

import content.quest.questJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * The impling scroll and jar generator
 */
class ImplingEquipment : Script {

    private val maxCharges = 100

    init {
        itemOption("Toggle-view", "impling_scroll") {
            if (tile !in Areas["puro_puro"]) {
                message("You can only use this in the Puro Puro Maze.")
                return@itemOption
            }
            // TODO the 634 interface for the scroll is unknown
            val lines = Tables.get("implings").rows().sortedBy { it.int("level") }.map {
                val name = it.rowId.replace('_', ' ').replaceFirstChar(Char::uppercase)
                "$name: ${get("puro_puro_caught_${it.rowId}", 0)}"
            }
            questJournal("Implings Caught", lines)
        }

        itemOption("Butterfly-jar", "jar_generator") {
            generate("butterfly_jar", 1)
        }

        itemOption("Impling-jar", "jar_generator") {
            generate("impling_jar", 3)
        }

        itemOption("Check", "jar_generator") {
            val charges = get("jar_generator_charges", maxCharges)
            message("Your jar generator has $charges ${"charge".plural(charges)} left.") // TODO proper message
        }
    }

    private fun Player.generate(jar: String, cost: Int) {
        val charges = get("jar_generator_charges", maxCharges)
        if (charges < cost) {
            message("Your jar generator doesn't have enough charges left to make that.") // TODO proper message
            return
        }
        if (!inventory.add(jar)) {
            message("You don't have enough inventory space.")
            return
        }
        set("jar_generator_charges", charges - cost)
        if (charges == cost) {
            inventory.remove("jar_generator")
            clear("jar_generator_charges")
            message("Your jar generator has run out of charges and disintegrates.") // TODO proper message
        }
    }
}

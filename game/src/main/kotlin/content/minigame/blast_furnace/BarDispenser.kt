package content.minigame.blast_furnace

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class BarDispenser : Script {

    init {
        objectOperate("Search", "blast_furnace_dispenser_empty") {
            open("blast_furnace_bar_stock")
        }

        objectOperate("Take", "blast_furnace_dispenser_cooled") {
            open("blast_furnace_bar_stock")
        }

        itemOnObjectOperate("bucket_of_water", "blast_furnace_dispenser_*") { (target) ->
            cool(target)
        }

        interfaceOption("Take 1", "blast_furnace_bar_stock:*") {
            take(it.component.removeSuffix("_name"), 1)
        }

        interfaceOption("Take All", "blast_furnace_bar_stock:*") {
            take(it.component.removeSuffix("_all"), Int.MAX_VALUE)
        }
    }

    private fun Player.cool(target: GameObject) {
        when (get("blast_furnace_dispenser", "empty")) {
            "empty" -> message("There's nothing to cool off!") // TODO proper message
            "cooled" -> message("These bars have already cooled off!") // TODO proper message
            "hot" -> {
                if (!inventory.replace("bucket_of_water", "bucket")) {
                    return
                }
                anim("blast_furnace_throw_bucket")
                // Everyone nearby gets their bars cooled too
                // https://oldschool.runescape.wiki/w/Bar_dispenser
                for (player in Players) {
                    if (player["blast_furnace_dispenser", "empty"] == "hot" && player.tile.within(target.tile, 5)) {
                        player["blast_furnace_dispenser"] = "cooled"
                        player.sound("blast_furnace_cooldown")
                    }
                }
            }
        }
    }

    private fun Player.take(bar: String, amount: Int) {
        val stored = get("blast_furnace_$bar", 0)
        if (stored == 0 || get("blast_furnace_dispenser", "empty") != "cooled") {
            return
        }
        val taken = minOf(amount, stored, inventory.spaces)
        if (taken == 0) {
            inventoryFull()
            return
        }
        if (!inventory.add(bar, taken)) {
            return
        }
        dec("blast_furnace_$bar", taken)
        if (Tables.get("blast_furnace_ores").rows().flatMap { it.itemList("bars") }.all { get("blast_furnace_$it", 0) == 0 }) {
            set("blast_furnace_dispenser", "empty")
        }
    }
}

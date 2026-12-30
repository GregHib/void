package content.area.misthalin.varrock

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

/**
 * Grown in the palace garden by Garden of Tranquillity; up to four fruit can be picked.
 * Source: "White tree" page of the RuneScape Wiki, January 2011
 */
class WhiteTree : Script {

    init {
        playerSpawn {
            if (get("white_tree_fruit_stage", FULL) < FULL) {
                timers.start("white_tree_regrow")
            }
        }

        objectOperate("Pick-fruit", "white_tree_patch_fruit_*") {
            if (!inventory.add("white_tree_fruit")) {
                inventoryFull()
                return@objectOperate
            }
            anim("picking_high")
            set("white_tree_fruit_stage", get("white_tree_fruit_stage", FULL) - 1)
            message("You pick a fruit from the White Tree.") // TODO proper message
            set("master_scrumper_task", true)
            timers.startIfAbsent("white_tree_regrow")
        }

        timerStart("white_tree_regrow") {
            TimeUnit.MINUTES.toTicks(10) // TODO unknown, guessed
        }

        timerTick("white_tree_regrow") {
            if (inc("white_tree_fruit_stage") >= FULL) Timer.CANCEL else Timer.CONTINUE
        }
    }

    private companion object {
        const val FULL = 12
    }
}

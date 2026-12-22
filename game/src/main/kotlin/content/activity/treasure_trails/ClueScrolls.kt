package content.activity.treasure_trails

import content.entity.player.dialogue.type.item
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class ClueScrolls(val trail: TreasureTrail, val fonts: FontDefinitions) : Script {

    init {
        itemOption("Read", "clue_scroll_*") { (item) ->
            val step = Rows.getOrNull("clue_steps.${item.id}") ?: return@itemOption
            val map = step.stringOrNull("interface")
            if (map != null) {
                open(map)
            } else {
                read(step.stringOrNull("text") ?: return@itemOption)
            }
        }

        itemOption("Open", "scroll_box_*") { (item, slot) ->
            openBox(item.id, slot)
        }

        takeable("clue_scroll_*,*scroll_box_*,casket_easy*,casket_medium*,casket_hard*,*casket_elite") { item, _ ->
            if (trail.onTrail(this)) {
                message("You can only have one treasure trail at a time.") // TODO proper message
                return@takeable null
            }
            item.id
        }

        itemRemoved("clue_scroll_*", "inventory") {
            // Neither solved nor banked
            if (!trail.onTrail(this)) {
                // Still set when this scroll was found after losing another
                if (contains("clue_trail_dropped")) {
                    clear("clue_trail_scroll")
                }
                set("clue_trail_dropped", tile.id)
            }
        }

        taken("clue_scroll_*") { item ->
            if (get("clue_trail_dropped", -1) == item.tile.id) {
                clear("clue_trail_dropped")
            }
        }

        itemAdded("clue_scroll_*", "inventory") {
            // Items kept on death are taken away and given back
            if (dead) {
                clear("clue_trail_dropped")
            }
        }
    }

    private suspend fun Player.openBox(box: String, slot: Int) {
        val clue = trail.nextClue(this, trail.tier(box))
        if (inventory.replace(slot, box, clue)) {
            set("clue_trail_scroll", clue)
            item(clue, "You've found another clue!")
        }
    }

    private fun Player.read(text: String) {
        if (!open("clue_scroll_text")) {
            return
        }
        val lines = fonts.get("q8_full").splitLines(text, TEXT_WIDTH)
        val top = (LINES - lines.size) / 2
        for (line in 0 until LINES) {
            interfaces.sendText("clue_scroll_text", "line${line + 1}", lines.getOrElse(line - top) { "" })
        }
    }

    private companion object {
        private const val LINES = 8
        private const val TEXT_WIDTH = 250
    }
}

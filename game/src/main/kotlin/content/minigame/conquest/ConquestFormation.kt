package content.minigame.conquest

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.sendInterfaceSettings
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Knight Dorian's formation blackboard: drag the squad's troops onto the squares they start a Conquest on.
 * Troop n's label is shown whilst it's unplaced, square n shows whichever troop's position is n (clientscripts 503, 1377).
 */
class ConquestFormation : Script {

    init {
        objectOperate("Formation", "conquest_formation_blackboard") {
            openFormation()
        }

        npcOperate("Formation", "knight_dorian_pest_control") {
            openFormation()
        }

        interfaceSwap("conquest_formation:*", "conquest_formation:*") { fromId, toId, _, _ ->
            move(fromId.substringAfter(":"), toId.substringAfter(":"))
            // The drag script marks the board as loading until the server replies
            sendVariable("conquest_loading")
        }

        interfaceOption("Default", "conquest_formation:default") {
            for (row in Tables.get("conquest_default_squad").rows()) {
                val slot = row.stringId.substringAfterLast("_")
                set("conquest_position_$slot", if (get("conquest_troop_$slot", "none") == "none") 0 else row.int("position"))
            }
        }

        interfaceOption("Reset", "conquest_formation:reset") {
            for (slot in 1..10) {
                set("conquest_position_$slot", 0)
            }
        }

        interfaceOption("Accept", "conquest_formation:accept") {
            close("conquest_formation")
        }
    }

    private fun Player.move(from: String, to: String) {
        val slot = when {
            from.startsWith("troop_") -> from.removePrefix("troop_").toInt()
            from.startsWith("square_") -> troopAt(from.removePrefix("square_").toInt()) ?: return
            else -> return
        }
        if (get("conquest_troop_$slot", "none") == "none") {
            return
        }
        when {
            // Back to the unplaced troops
            to.startsWith("troop_") -> set("conquest_position_$slot", 0)
            to.startsWith("square_") -> {
                // TODO only the squares shaded blue should be allowed, which they are is unknown
                val square = to.removePrefix("square_").toInt()
                val occupant = troopAt(square)
                if (occupant != null && occupant != slot) {
                    set("conquest_position_$occupant", get("conquest_position_$slot", 0))
                }
                set("conquest_position_$slot", square)
            }
        }
    }

    private fun Player.troopAt(square: Int): Int? = (1..10).firstOrNull { get("conquest_position_$it", 0) == square }

    companion object {
        fun Player.openFormation() {
            open("conquest_formation")
            // Troops and squares can be both dragged (depth 1) and dropped onto
            val names = (1..10).map { "troop_$it" } + (1..SQUARES).map { "square_$it" }
            for (name in names) {
                val component = InterfaceDefinitions.getComponent("conquest_formation", name) ?: continue
                sendInterfaceSettings(component.id, -1, -1, DRAG_SETTINGS)
            }
        }

        private const val SQUARES = 60
        private const val DRAG_SETTINGS = (1 shl 18) or (1 shl 21)
    }
}

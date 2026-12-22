package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * Digging up what a map, riddle or set of coordinates leads to.
 */
class ClueDigging(val trail: TreasureTrail) : Script {

    init {
        itemOption("Dig", "spade") {
            val clue = trail.buried(this) ?: return@itemOption
            delay(2)
            if (navigate(this, clue) && trail.unguarded(this, clue)) {
                trail.complete(this, clue)
            }
        }
    }

    private fun navigate(player: Player, clue: String): Boolean {
        if (Tables.string("clue_steps.$clue.type") != "coordinate" || TOOLS.all { player.inventory.contains(it) }) {
            return true
        }
        player.message("You need a sextant, watch and chart to follow these coordinates.") // TODO proper message
        return false
    }

    private companion object {
        private val TOOLS = listOf("sextant", "watch", "chart")
    }
}

package content.activity.treasure_trails

import content.activity.treasure_trails.ClueGuardians.Companion.guardedClue
import content.activity.treasure_trails.ClueScroll.Companion.clueStep
import content.activity.treasure_trails.ClueScroll.Companion.clueTier
import content.activity.treasure_trails.ClueScroll.Companion.completeClue
import content.activity.treasure_trails.EliteClues.Companion.clueObstacle
import content.activity.treasure_trails.EliteClues.Companion.clueSpot
import content.area.wilderness.inWilderness
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory

/**
 * Digging up what a map, riddle or set of coordinates leads to.
 */
class ClueDigging : Script {

    init {
        itemOption("Dig", "spade") {
            val clue = buriedClue() ?: return@itemOption
            delay(2)
            if (navigate(this, clue) && unguardedClue(clue)) {
                completeClue(clue)
            }
        }
    }

    private fun navigate(player: Player, clue: String): Boolean {
        if (Tables.string("clue_steps.$clue.type") != "coordinate" || TOOLS.all { player.inventory.contains(it) }) {
            return true
        }
        player.message("Nothing interesting happens.")
        return false
    }

    companion object {
        private val TOOLS = listOf("sextant", "watch", "chart")

        /**
         * The clue solved by digging where the player is stood
         */
        fun Player.buriedClue(): String? = clueStep { step ->
            when (step.string("type")) {
                "map", "dig", "coordinate" -> step.tileList("tiles").any { tile.within(it, step.int("radius")) }
                "scan", "compass" -> tile == clueSpot(step.rowId)
                else -> false
            }
        }?.rowId

        /**
         * Coordinates of hard clues always have a wizard guarding them, elite clues only when it's their obstacle.
         */
        fun Player.unguardedClue(clue: String): Boolean {
            val tier = clueTier(clue)
            val guarded = when (tier) {
                "hard" -> Tables.string("clue_steps.$clue.type") == "coordinate"
                "elite" -> clueObstacle() == "wizard"
                else -> false
            }
            if (!guarded) {
                return true
            }
            val wizard = when {
                tier == "elite" && inWilderness -> "guthix_wizard_level_110"
                tier == "elite" -> "guthix_wizard_level_125"
                inWilderness -> "zamorak_wizard"
                else -> "saradomin_wizard"
            }
            val god = wizard.substringBefore("_").replaceFirstChar { it.uppercase() }
            return !guardedClue(clue, wizard, "For $god!")
        }
    }
}

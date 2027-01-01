package content.activity.treasure_trails

import content.activity.treasure_trails.EliteClues.Companion.clueSeal
import content.activity.treasure_trails.EliteClues.Companion.unsealClue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random
import kotlin.math.abs
import kotlin.math.sign

/**
 * Three interlaced paths of runes which seal elite scroll boxes and caskets until all the runes match where they cross.
 * https://runescape.wiki/w/Treasure_Trails/Guide/Celtic_knots
 */
class CelticKnot : Script {

    init {
        itemOption("Open", "puzzle_scroll_box_elite,puzzle_casket_elite") {
            if (clueSeal() == "celtic_knot") {
                if (get("celtic_knot_pattern", 0) == 0) {
                    shuffle(this)
                }
                val knot = get("celtic_knot", "celtic_knot_1")
                open(knot)
                for (path in 1..PATHS) {
                    draw(this, knot, path, clockwise = true, cycles = 1)
                }
                sendScript(Tables.int("celtic_knots.$knot.script"), emptyList())
            }
        }

        interfaceOption(id = "celtic_knot_*:rotate_*") {
            rotate(this, it.id, it.component.removePrefix("rotate_").toInt())
        }

        interfaceOption("Unlock", "celtic_knot_*:unlock") {
            if (!solved(this, it.id)) {
                message("The box fails to open. This isn't the right combination.")
                return@interfaceOption
            }
            clear("celtic_knot_pattern")
            closeMenu()
            message("You succeed! The box opens.")
            unsealClue()
        }

        interfaceOption("Close", "celtic_knot_*:close") {
            closeMenu()
        }
    }

    private fun shuffle(player: Player) {
        val knot = "celtic_knot_${random.nextInt(1, 5)}"
        player["celtic_knot"] = knot
        player["celtic_knot_pattern"] = random.nextInt(1, PATTERNS + 1)
        player["celtic_knot_runes"] = random.nextInt(RUNES)
        do {
            for (path in 1..PATHS) {
                player["celtic_knot_path_$path"] = random.nextInt(LENGTH)
            }
        } while (solved(player, knot))
    }

    private fun rotate(player: Player, knot: String, arrow: Int) {
        val turn = Tables.intList("celtic_knots.$knot.arrows")[arrow - 1]
        val path = abs(turn)
        val variable = "celtic_knot_path_$path"
        player[variable] = Math.floorMod(player[variable, 0] + turn.sign, LENGTH)
        draw(player, knot, path, clockwise = turn < 0, cycles = TURN_CYCLES)
        player.sendScript(Tables.int("celtic_knots.$knot.script"), emptyList())
    }

    private fun draw(player: Player, knot: String, path: Int, clockwise: Boolean, cycles: Int) {
        val script = Tables.int("celtic_knots.$knot.script") + if (clockwise) path else PATHS + path
        player.sendScript(script, listOf(player["celtic_knot_path_$path", 0], player["celtic_knot_runes", 0], cycles))
    }

    /**
     * Paths only line up in their original position, except for the last knot which can also be turned half way around.
     */
    private fun solved(player: Player, knot: String): Boolean {
        val turned = player["celtic_knot_path_1", 0]
        if (turned != 0 && (knot != "celtic_knot_4" || turned != LENGTH / 2)) {
            return false
        }
        return player["celtic_knot_path_2", 0] == turned && player["celtic_knot_path_3", 0] == turned
    }

    private companion object {
        private const val PATHS = 3
        private const val LENGTH = 16
        private const val PATTERNS = 5
        private const val RUNES = 19
        private const val TURN_CYCLES = 15
    }
}

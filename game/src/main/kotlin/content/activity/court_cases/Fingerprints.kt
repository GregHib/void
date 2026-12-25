package content.activity.court_cases

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.suspend.Suspension

/**
 * Interface 986: the culprit's fingerprint is matched to one of three suspects. The client magnifies the suspect
 * in varbit 7920 from the print set in varbit 7919 (script 3437); the server sends the thumbnails and names.
 */
class Fingerprints : Script {

    init {
        interfaceOpened("court_fingerprints") {
            val case = get("court_case", 0)
            val scene = get("court_scene_print", "")
            val row = if (scene != "") "court_scene_prints.$scene" else "court_cases.$case"
            val set = Tables.intOrNull("$row.print") ?: return@interfaceOpened
            val suspects = Tables.stringList("$row.suspects")
            set("court_print", set)
            set("court_print_selected", 0)
            val nobody = Tables.boolOrNull("$row.nobody") == true
            val shown = (1..3).map { model(set, it) }
            interfaces.sendModel("court_fingerprints", "culprit_print", if (nobody) culprit.first { it !in shown } else culprit[set - 1])
            Tables.stringOrNull("$row.label")?.let { interfaces.sendText("court_fingerprints", "culprit_name", it) }
            for (slot in 1..3) {
                val name = suspects.getOrNull(slot - 1)
                interfaces.sendVisibility("court_fingerprints", "print_$slot", name != null)
                interfaces.sendVisibility("court_fingerprints", "name_$slot", name != null)
                if (name == null) {
                    continue
                }
                interfaces.sendModel("court_fingerprints", "print_$slot", model(set, slot))
                interfaces.sendText("court_fingerprints", "name_$slot", name)
            }
        }

        interfaceOption("Magnify", "court_fingerprints:print_*") {
            set("court_print_selected", it.interfaceComponent.substringAfterLast("_").toInt())
        }

        interfaceOption("Confirm", "court_fingerprints:confirm") {
            val selected = get("court_print_selected", 0)
            if (selected == 0) {
                message("Magnify a suspect's fingerprint first.") // TODO proper message
                return@interfaceOption
            }
            // One comparison for each print, and the wording, from a recording of 15 September 2011 (youtu.be/LGsAIsAzJ2g at
            // 127 s and 142 s).
            val scene = get("court_scene_print", "")
            if (scene != "") {
                val bit = 1 shl Tables.int("court_scene_prints.$scene.id")
                val confirmed = get("court_scene_prints_confirmed", 0)
                if (confirmed and bit != 0) {
                    message("You have already confirmed a fingerprint match.")
                    return@interfaceOption
                }
                set("court_scene_prints_confirmed", confirmed or bit)
                val matched = selected == slot(get("court_print", 0)) && Tables.boolOrNull("court_scene_prints.$scene.nobody") != true
                set("court_scene_result", if (matched) 1 else 2)
                close("court_fingerprints")
                return@interfaceOption
            }
            if (get("court_print_confirmed", 0) != 0) {
                message("You have already confirmed a fingerprint match.")
                return@interfaceOption
            }
            close("court_fingerprints")
            set("court_print_confirmed", selected)
            message(if (selected == slot(get("court_print", 0))) "You have discovered a matching fingerprint." else "You fail to identify a matching fingerprint.")
        }

        interfaceClosed("court_fingerprints") {
            clear("court_scene_print")
            // A trial waiting on a new comparison carries on.
            (suspension as? Suspension.IntEntry)?.resume(get("court_scene_result", 0))
        }
    }

    companion object {
        // Scripts 3438-3440: the model each of ten print sets gives.
        private val culprit = intArrayOf(57722, 57740, 57744, 57742, 57748, 57745, 57738, 57743, 57747, 57744)
        private val second = intArrayOf(57740, 57744, 57722, 57745, 57742, 57748, 57743, 57747, 57738, 57740)
        private val third = intArrayOf(57747, 57743, 57738, 57744, 57740, 57722, 57745, 57748, 57742, 57747)

        /**
         * Whether [player] matched the culprit's print on the case's fingerprint report.
         */
        fun matched(player: Player): Boolean {
            val set = Tables.intOrNull("court_cases.${player["court_case", 0]}.print") ?: return false
            return player["court_print_confirmed", 0] == slot(set)
        }

        /**
         * Script 3437: which of the three slots shows the culprit's own print for a [set].
         */
        private fun slot(set: Int) = when (set) {
            1, 2, 10 -> 1
            3, 4, 5 -> 3
            else -> 2
        }

        private fun model(set: Int, slot: Int): Int {
            val order = when (set) {
                1, 2 -> listOf(culprit, second, third)
                3, 4, 5 -> listOf(second, third, culprit)
                10 -> listOf(culprit, second, third)
                else -> listOf(third, culprit, second)
            }
            return order[slot - 1][set - 1]
        }
    }
}

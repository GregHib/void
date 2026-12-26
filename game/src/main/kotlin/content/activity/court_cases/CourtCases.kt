package content.activity.court_cases

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit

/**
 * Court Cases, the Distraction and Diversion of 9 June 2010 and 1 September 2010 at the Seers' Village courthouse.
 * https://runescape.wiki/w/Court_Cases?oldid=3823739
 */
class CourtCases : Script {

    init {
        playerSpawn {
            refreshSummons(this)
        }

        variableSet("court_case,court_reward,court_case_complete_*,unlocked_emote_faint") { _, _, _ ->
            refreshSummons(this)
        }
    }

    companion object {
        const val CASES = 16

        fun unlocked(player: Player) = player.questCompleted("kings_ransom")

        fun completed(player: Player): Int = (1..CASES).count { complete(player, it) }

        fun complete(player: Player, case: Int): Boolean = player[completeVariable(case), false]

        /**
         * The Mime's case shares its varbit with the Faint emote it unlocks.
         */
        fun completeVariable(case: Int) = if (case == MIME) "unlocked_emote_faint" else "court_case_complete_$case"

        /**
         * Whether [player] has picked a side on [case] and not yet won it.
         */
        fun onCase(player: Player, case: Int): Boolean = player["court_case", 0] == case && active(player)

        fun active(player: Player): Boolean = player["court_case", 0] != 0 && player["court_side", "none"] != "none" && player["court_reward", 0] == 0

        fun prosecuting(player: Player): Boolean = player["court_side", "none"] == "prosecute"

        /**
         * Guards a witness or defendant's interview: false (after the clerk's telling off) if [player] isn't working on [case].
         */
        suspend fun interviewing(player: Player, case: Int): Boolean {
            if (player["court_case", 0] != case || player["court_reward", 0] != 0) {
                return false
            }
            if (player["court_side", "none"] == "none") {
                player.npc<Angry>("court_clerk", "Hey! You need to speak to me before you can speak to the witnesses! We can't have you investigating a case you haven't started yet.")
                return false
            }
            return true
        }

        /**
         * Days before a second batch case can be heard, a fortnight after the last case was completed.
         */
        fun daysLeft(player: Player): Int {
            val case = player["court_case", 0]
            if (case == 0 || Tables.int("court_cases.$case.batch") != 2) {
                return 0
            }
            val last = player["court_last_case", 0]
            if (last == 0) {
                return 0
            }
            val wait = TimeUnit.DAYS.toSeconds(Settings["courtCases.batchTwoWaitDays", 14].toLong())
            val left = last + wait - epochSeconds()
            if (left <= 0) {
                return 0
            }
            return ((left + SECONDS_IN_DAY - 1) / SECONDS_IN_DAY).toInt()
        }

        /**
         * Takes the case's papers and forgets all the work done on it.
         */
        fun clear(player: Player) {
            for (item in listOf("court_summons", "case_report_1", "case_report_2", "case_report_3", "crime_scene_viewing_orb", "magnifying_glass_court_cases", "bat_in_a_box")) {
                player.inventory.remove(item, player.inventory.count(item))
            }
            player["court_case"] = 0
            player["court_side"] = "none"
            player["court_print_confirmed"] = 0
            player["court_scene_notes"] = 0
            player["court_scene_result"] = 0
            player["court_scene_prints_confirmed"] = 0
            for (i in 1..5) {
                player["court_interviewed_$i"] = false
                player["court_found_$i"] = false
            }
        }

        private const val SECONDS_IN_DAY = 86400L
        private const val MIME = 6

        private fun refreshSummons(player: Player) {
            player["court_summons_wanted"] = unlocked(player) &&
                complete(player, 1) &&
                player["court_case", 0] == 0 &&
                player["court_reward", 0] == 0 &&
                completed(player) < CASES &&
                !player.ownsItem("court_summons")
        }
    }
}

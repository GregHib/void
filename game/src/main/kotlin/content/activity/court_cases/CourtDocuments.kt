package content.activity.court_cases

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.FontDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.random

/**
 * The court summons, which names a case when first read, and the case reports from the filing cabinet.
 */
class CourtDocuments(private val fonts: FontDefinitions) : Script {

    init {
        itemOption("Read", "court_summons") {
            val case = summoned(this)
            if (case == 0) {
                message("The summons is blank.") // TODO proper message
                return@itemOption
            }
            val days = CourtCases.daysLeft(this)
            // "Please present yourself to the court clerk in 13 days' time." with the days in red, on a summons of
            // 4 October 2010 (runescape.wiki/w/File:Frog_Prince_Court_Summons_13_days_left.png). One day's wording is a guess.
            val wait = "in <col=ff0000>$days ${if (days == 1) "day's" else "days'"} time</col>."
            read("Court summons", Tables.stringList("court_cases.$case.summons").map { if (days > 0) it.replace("at your earliest convenience.", wait) else it })
        }

        itemOption("Read", "case_report_*") { (item) ->
            val case = get("court_case", 0)
            if (!CourtCases.active(this)) {
                for (report in listOf("case_report_1", "case_report_2", "case_report_3")) {
                    inventory.remove(report, inventory.count(report))
                }
                npc<Angry>("court_clerk", "Hey! You shouldn't have this. It's confidential material, and you'd be taken to court for stealing it.")
                return@itemOption
            }
            val report = item.id.removePrefix("case_")
            if (report == "report_1" && Tables.intOrNull("court_cases.$case.culprit") != null) {
                open("court_fingerprints")
                return@itemOption
            }
            val lines = Tables.stringListOrNull("court_cases.$case.$report")
            if (lines == null) {
                message("There is nothing written on it.") // TODO proper message
                return@itemOption
            }
            read("Case report ${report.removePrefix("report_")}", lines)
            val thought = Tables.stringOrNull("court_cases.$case.thought")
            if (report == "report_2" && !thought.isNullOrEmpty()) {
                player<Neutral>(thought)
            }
        }

        destroyed("court_summons") {
            // "Destroying this scroll will clear all the work you've done on the case."
            CourtCases.clear(this)
        }
    }

    private fun Player.read(title: String, lines: List<String>) {
        questJournal(title, lines.flatMap { if (it.isEmpty()) listOf("") else fonts.get("q8_full").splitLines(it, SCROLL_WIDTH) })
    }

    companion object {
        private const val SCROLL_WIDTH = 380

        // The wiki calls batch one "rare" and batch two "very rare"; the weights are a guess.
        private const val BATCH_ONE_WEIGHT = 4

        /**
         * The case a held summons names, drawing one the first time; the first case is always the mugger's.
         */
        fun summoned(player: Player): Int {
            val current = player["court_case", 0]
            if (current != 0) {
                return current
            }
            if (!player.inventory.contains("court_summons") || !CourtCases.unlocked(player) || player["court_reward", 0] != 0) {
                return 0
            }
            val left = (1..CourtCases.CASES).filter { !CourtCases.complete(player, it) }
            val case = when {
                left.isEmpty() -> return 0
                left.contains(1) -> 1
                else -> left.flatMap { case -> List(if (Tables.int("court_cases.$case.batch") == 1) BATCH_ONE_WEIGHT else 1) { case } }.random(random)
            }
            player["court_case"] = case
            return case
        }
    }
}

package content.activity.court_cases

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.obj.replace

class FilingCabinet : Script {

    init {
        objectOperate("Open", "court_filing_cabinet") { (target) ->
            anim("open_chest") // TODO proper anim
            target.replace("court_filing_cabinet_open", ticks = 100)
        }

        objectOperate("Close", "court_filing_cabinet_open") { (target) ->
            target.replace("court_filing_cabinet")
        }

        objectOperate("Search", "court_filing_cabinet_open") {
            if (!CourtCases.active(this)) {
                npc<Angry>("court_clerk", "Hey! You need to speak to me before you can access case files! We can't have you investigating a case you haven't started yet.")
                return@objectOperate
            }
            item("case_report_1", "You search the filing cabinet and find some information relevant to your case.")
            val case = get("court_case", 0)
            val papers = mutableListOf<String>()
            for (report in 1..3) {
                val fingerprints = report == 1 && Tables.intOrNull("court_cases.$case.culprit") != null
                if (fingerprints || Tables.stringListOrNull("court_cases.$case.report_$report") != null) {
                    papers.add("case_report_$report")
                }
            }
            if (Tables.boolOrNull("court_cases.$case.orb") == true) {
                papers.add("crime_scene_viewing_orb")
            }
            for (paper in papers) {
                if (!ownsItem(paper)) {
                    addOrDrop(paper)
                }
            }
        }
    }
}

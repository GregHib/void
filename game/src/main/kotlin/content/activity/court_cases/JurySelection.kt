package content.activity.court_cases

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close

/**
 * Interface 987: one of twelve jurors is picked for the summary to be aimed at. The client highlights the juror
 * in varbit 7933 and shows their background on hover when a ring of charos (a) is worn (scripts 3441-3448).
 */
class JurySelection : Script {

    init {
        interfaceOpened("court_jury") {
            set("court_juror", 0)
        }

        interfaceOption("Select", "court_jury:juror_*") {
            set("court_juror", it.interfaceComponent.substringAfterLast("_").toInt())
        }

        interfaceOption("Confirm Selection", "court_jury:confirm") {
            if (get("court_juror", 0) == 0) {
                message("Choose a member of the Jury first.") // TODO proper message
                return@interfaceOption
            }
            close("court_jury")
            CourtTrial.summarise(this)
        }
    }
}

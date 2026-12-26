package content.activity.court_cases

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.skill.summoning.follower
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

/**
 * The courthouse's guards and the stairs down to the courtroom.
 */
class Courthouse : Script {

    init {
        npcOperate("Talk-to", "guard_seers_village") {
            player<Quiz>("What is this place?")
            npc<Neutral>("The Seers' Village courthouse. We give all criminals a fair trial, by a jury of their peers. Or whoever we can round up from the pub.")
        }

        npcOperate("Talk-to", "guard_seers_village_2") {
            if (CourtCases.active(this)) {
                npc<Happy>("Working hard on a case? Keep up the good work!")
                return@npcOperate
            }
            npc<Neutral>("Welcome to the Seers' Village courthouse. Court is not in session today, so you're not allowed to go downstairs.")
            message("You need to collect and read a court summons.")
        }

        // The people held in the cells can't be reached, so they are spoken to through the bars.
        npcApproach("Talk-to", "court_cell_*") { interact ->
            approachRange(1)
            interact.operate()
        }

        objectOperate("Climb-down", "courthouse_stairs") {
            if (!CourtCases.unlocked(this) || get("court_case", 0) == 0 || get("court_reward", 0) != 0) {
                statement("Court is not in session today.")
                message("You need to collect and read a court summons.")
                return@objectOperate
            }
            if (!CourtCases.active(this)) {
                npc<Angry>("court_clerk", "Hey! You need to speak to me before you can go to court! We can't have you arguing a case you haven't started yet.")
                return@objectOperate
            }
            if (follower != null) {
                npc<Angry>("court_clerk", "Hey, we don't allow pets in the Court Room.")
                return@objectOperate
            }
            choice("Are you sure you're ready for court?") {
                option("Yes") {
                    CourtTrial.begin(this)
                }
                option("No")
            }
        }
    }
}

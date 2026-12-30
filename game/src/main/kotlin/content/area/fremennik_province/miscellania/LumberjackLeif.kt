package content.area.fremennik_province.miscellania

import content.area.fremennik_province.miscellania.Kingdom.Companion.askApproval
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

/**
 * https://runescape.wiki/w/Transcript:Lumberjack_Leif
 */
class LumberjackLeif : Script {

    init {
        npcOperate("Talk-to", "lumberjack_leif_miscellania") {
            val regent = Kingdom.regent(this)
            npc<Neutral>(if (regent) "Good day, Your Royal Highness." else "Hello.")
            choice("What would you like to talk about?") {
                option("Lumberjack Leif.") {
                    player<Quiz>("Good day. What are you doing?")
                    npc<Neutral>("I'm cutting down maple trees for their wood. It's a living.")
                    player<Neutral>("Good luck with that.")
                    npc<Happy>(if (regent) "Thank you, Your Royal Highness." else "Thanks.")
                }
                option("Your approval rating.") {
                    askApproval()
                }
            }
        }
    }
}

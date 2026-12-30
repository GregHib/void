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
 * https://runescape.wiki/w/Transcript:Fisherman_Frodi
 */
class FishermanFrodi : Script {

    init {
        npcOperate("Talk-to", "fisherman_frodi_miscellania") {
            val regent = Kingdom.regent(this)
            npc<Neutral>(if (regent) "Good day, Your Royal Highness." else "Hello.")
            choice("What would you like to talk about?") {
                option("Fisherman Frodi.") {
                    player<Quiz>("Good day. What are you doing?")
                    if (regent) {
                        npc<Neutral>("You know very well what I'm doing, Your Royal Highness.")
                        player<Happy>("Just teasing!")
                        return@option
                    }
                    npc<Neutral>("I'm painting my toenails... what's it look like I'm doing? Silly outsider...")
                    player<Neutral>("Erm, good luck with that.")
                    npc<Neutral>("Thanks.")
                }
                option("Your approval rating.") {
                    askApproval()
                }
            }
        }
    }
}

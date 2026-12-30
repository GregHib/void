package content.area.fremennik_province.miscellania

import content.area.fremennik_province.miscellania.Kingdom.Companion.askApproval
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

/**
 * https://runescape.wiki/w/Transcript:Carpenter_Kjallak
 */
class CarpenterKjallak : Script {

    init {
        npcOperate("Talk-to", "carpenter_kjallak_miscellania") {
            if (!Kingdom.etceteria(this)) {
                npc<Angry>("Hey! This is the Queen's forest. You'll need her approval to make use of it.")
                return@npcOperate
            }
            choice("What would you like to talk about?") {
                option("Carpenter Kjallak.") {
                    player<Quiz>("Good day. What are you doing?")
                    npc<Neutral>("I'm cutting down mahogany and teak trees to make into furniture. It takes a while.")
                    player<Neutral>("Good luck with that.")
                    npc<Happy>("Thank you, Your Royal Highness.")
                }
                option("Your approval rating.") {
                    askApproval()
                }
            }
        }
    }
}

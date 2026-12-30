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
 * https://runescape.wiki/w/Transcript:Farmer_Fromund
 */
class FarmerFromund : Script {

    init {
        npcOperate("Talk-to", "farmer_fromund_miscellania") {
            if (!Kingdom.etceteria(this)) {
                npc<Angry>("Hey! This is the Queen's farm. You'll need her approval to make use of it.")
                return@npcOperate
            }
            choice("What would you like to talk about?") {
                option("Farmer Fromund.") {
                    player<Quiz>("Good day. What are you doing?")
                    npc<Neutral>("I'm tending to these farming patches. They need a little more work before I can plant anything.")
                    choice {
                        option<Neutral>("Good luck with that.") {
                            npc<Happy>("Thank you, Your Royal Highness.")
                        }
                        option<Quiz>("What's wrong with the patches?") {
                            npc<Neutral>("The centre patch is full of weeds, and as soon as I clear them they grow back. The south patch is always far too dry. And the soil in the north patch is terrible; it needs a good dose of compost.")
                        }
                    }
                }
                option("Your approval rating.") {
                    askApproval()
                }
            }
        }
    }
}

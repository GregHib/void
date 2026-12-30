package content.area.fremennik_province.miscellania

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * https://runescape.wiki/w/Transcript:Flower_Girl
 */
class FlowerGirl : Script {

    init {
        npcOperate("Talk-to", "flower_girl_miscellania") {
            val regent = Kingdom.regent(this)
            npc<Neutral>(if (regent) "Good day, Your Royal Highness." else "Hello.")
            player<Quiz>("Good day. What are you doing?")
            npc<Quiz>("I'm selling flowers, 15gp for three. Would you like some${if (regent) ", Your Highness" else ""}?")
            if (!inventory.contains("coins", 15)) {
                player<Sad>("I don't have enough money.")
                return@npcOperate
            }
            choice {
                option<Happy>("Yes, please.") {
                    if (inventory.remove("coins", 15)) {
                        addOrDrop("flowers_mixed")
                        npc<Happy>("Thank you! Here you go.")
                    }
                }
                option<Neutral>("No, thank you.")
            }
        }
    }
}

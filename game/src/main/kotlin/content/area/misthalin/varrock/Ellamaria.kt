package content.area.misthalin.varrock

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

class Ellamaria : Script {

    init {
        npcOperate("Talk-to", "ellamaria") {
            npc<Neutral>("Hello there.") // TODO proper message
            // TODO Garden of Tranquillity: the ring is activated at the start of the quest
            if (!questCompleted("garden_of_tranquillity") || !inventory.contains("ring_of_charos")) {
                return@npcOperate
            }
            npc<Quiz>("That's an interesting ring you have there. Would you like me to unlock its full power?") // TODO proper message
            choice {
                option<Happy>("Yes please.") {
                    if (inventory.replace("ring_of_charos", "ring_of_charos_a")) {
                        item("ring_of_charos_a", "The ring of charos has been activated.") // TODO proper message
                    }
                }
                option<Neutral>("No thanks.")
            }
        }
    }
}

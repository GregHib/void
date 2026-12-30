package content.area.fremennik_province.rellekka

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

class RellekkaHuntingExpert : Script {

    init {
        npcOperate("Talk-to", "hunting_expert_rellekka") {
            set("hunting_the_hunter_task", true)
            npc<Neutral>("Good day, you seem to have a keen eye. Maybe even some hunter's blood in that body of yours?")
            choice {
                option<Quiz>("Is there anything you can teach me?") {
                    npc<Neutral>("I can teach you how to hunt.")
                    player<Quiz>("What kind of creatures can I hunt?")
                    npc<Neutral>("Many creatures in many ways. You need to make some traps and catch birds!")
                }
                option<Neutral>("Nevermind.")
            }
        }
    }
}

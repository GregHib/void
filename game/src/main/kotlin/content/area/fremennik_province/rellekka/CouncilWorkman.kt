package content.area.fremennik_province.rellekka

import content.achievement.tasks
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

class CouncilWorkman : Script {

    init {
        npcOperate("Talk-to", "council_workman_rellekka") {
            player<Neutral>("Hello.")
            choice {
                option<Quiz>("So you fixed the bridge?") {
                    npc<Happy>("Aye, that I did. 'Twas real thirsty work too. If only some kind stranger would buy us a bit of beer to sup, eh? What with that inn at Seers' Village so close by and all, eh?")
                    npc<Neutral>("Just make sure yer don't get me none of that non alcoholic rubbish from that poison salesman guy at the tavern!")
                }
                tasks("fremennik_easy")
            }
        }
    }
}

package content.area.kandarin.seers_village

import content.achievement.taskMaster
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class Seer : Script {

    init {
        npcOperate("Talk-to", "seer_seers_village") {
            npc<Neutral>("Greetings. What can I do for you?") // TODO proper message
            taskMaster("seers_village_easy")
        }
    }
}

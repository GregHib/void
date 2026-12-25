package content.area.kandarin.ardougne

import content.achievement.taskMaster
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

class DoctorOrbon : Script {

    init {
        npcOperate("Talk-to", "doctor_orbon") {
            npc<Neutral>("How do you feel? No heavy flu or the shakes?") // TODO proper message
            player<Neutral>("No, I feel fine.")
            taskMaster("ardougne_easy")
        }
    }
}

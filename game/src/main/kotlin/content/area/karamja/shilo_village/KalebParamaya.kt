package content.area.karamja.shilo_village

import content.achievement.taskMaster
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class KalebParamaya : Script {

    init {
        npcOperate("Talk-to", "kaleb_paramaya_shilo_village") {
            npc<Happy>("Hello, welcome to the Paramaya Inn. What can I do for you?") // TODO proper message and room tickets
            taskMaster("karamja_medium")
        }
    }
}

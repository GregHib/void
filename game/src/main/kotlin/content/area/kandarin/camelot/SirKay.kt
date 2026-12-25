package content.area.kandarin.camelot

import content.achievement.taskMaster
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class SirKay : Script {

    init {
        npcOperate("Talk-to", "sir_kay_camelot_castle") {
            npc<Neutral>("Hello there. What can I do for you?") // TODO proper message
            taskMaster("seers_village_hard", "seers_village_elite")
        }
    }
}

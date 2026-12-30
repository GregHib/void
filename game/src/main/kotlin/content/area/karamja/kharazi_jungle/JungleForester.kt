package content.area.karamja.kharazi_jungle

import content.achievement.taskMaster
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class JungleForester : Script {

    init {
        npcOperate("Talk-to", "jungle_forester*") {
            npc<Neutral>("Hello there. What can I do for you?") // TODO proper message
            taskMaster("karamja_hard", "karamja_elite")
        }
    }
}

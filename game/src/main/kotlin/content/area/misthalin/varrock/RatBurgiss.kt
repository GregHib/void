package content.area.misthalin.varrock

import content.achievement.taskMaster
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class RatBurgiss : Script {

    init {
        npcOperate("Talk-to", "rat_burgiss") {
            npc<Neutral>("Hello there. What can I do for you?") // TODO proper message
            taskMaster("varrock_easy")
        }
    }
}

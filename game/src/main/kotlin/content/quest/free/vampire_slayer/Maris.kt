package content.quest.free.vampire_slayer

import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script

class Maris : Script {
    init {
        npcOperate("Talk-to", "maris") {
            when (quest("vampire_slayer")) {
                "unstarted" -> {
                    npc<Happy>("You look brave. You should speak to my husband, he is looking for an adventurer.")
                    player<Confused>("Hmm, maybe I'll speak to him.")
                }
                "completed" -> npc<Happy>("Thank you so much, Player. You've liberated our village and we will never forget.")
            }
        }
    }
}

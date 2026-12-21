package content.area.kandarin.baxtorian_falls

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script

class Gerald : Script {
    init {
        npcOperate("Talk-to", "gerald_baxtorian_falls") {
            when (quest("waterfall_quest")) {
                "unstarted" -> {
                    player<Neutral>("Hello there.")
                    npc<Neutral>("Good day to you traveller, are you here to fish or just looking around? I've caught some beauties down here.")
                    player<Neutral>("Really?")
                    npc<Neutral>("The last one was this big!")
                }
                "started" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Hello there.")
                    player<Neutral>("Have you seen a small boy?")
                    npc<Neutral>("Nope, plenty of small fish though.")
                }
                else -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Hello traveller. Are you here to fish or to hunt for treasure?")
                    player<Neutral>("Why do you say that?")
                    npc<Neutral>("Adventurers pass through here every week, they never find anything though.")
                }
            }
        }
    }
}

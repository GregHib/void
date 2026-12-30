package content.minigame.fishing_trawler

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.random

/**
 * https://oldschool.runescape.wiki/w/Transcript:Murphy?oldid=15281409#When_at_sea
 */
class MurphyAtSea : Script {

    init {
        npcOperate("Talk-to", "murphy_fishing_trawler,murphy_fishing_trawler_2") {
            npc<Neutral>("Whoooahh sailor!")
            choice {
                option("I've had enough, take me back.") {
                    turnBack()
                }
                option<Quiz>("How you doing Murphy?") {
                    when (random.nextInt(3)) {
                        0 -> npc<Happy>("Get those fishies!")
                        1 -> npc<Sad>("I think i'm feeling a bit sea sick!")
                        else -> npc<Neutral>("It's a fierce sea today traveller, you best hold on tight.")
                    }
                }
            }
        }
    }

    private suspend fun Player.turnBack() {
        player<Sad>("I've had enough, take me back.")
        npc<Laugh>("Hah! .. the soft land lovers lost their sea legs have they?")
        player<Neutral>("...Something like that.")
        npc<Neutral>("We're too far out now, It'd be dangerous.")
        choice {
            option<Angry>("I insist Murphy, take me back.") {
                npc<Sad>("Ok, ok, I'll try, but don't say I didn't warn you...")
                statement("Murphy attempts to sharply turn the large ship.")
                npc<Scared>("Save yourself! We're going down!")
                if (get("fishing_trawler_crew", false)) {
                    TrawlerWreck.sink(this)
                }
            }
            option<Neutral>("Okay then Murphy, just keep us afloat.") {
                npc<Happy>("That's the attitude sailor...Aaaaar!")
            }
        }
    }
}

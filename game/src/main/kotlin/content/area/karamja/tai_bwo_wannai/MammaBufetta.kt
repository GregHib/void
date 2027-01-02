package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.NoDisgust
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

class MammaBufetta : Script {

    init {
        // https://runescape.wiki/w/Transcript:Mamma_Bufetta
        npcOperate("Talk-to", "mamma_bufetta_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                about(target)
            }
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Happy>("I's been cooking up some roasted spiders....I can show you how to make 'em if you like?")
        choice {
            option<NoDisgust>("Errrr..yuck, roasted spiders, that sounds gross!") {
                npc<Neutral>("Well, you can suit yourself my friend, but I have to tell you they're delicious!")
                npc<Happy>("Mmmm, mmm, mmmmmm!")
            }
            option<Quiz>("Hmm, I guess it could be considered a delicacy, so yes please?") {
                npc<Happy>("Ok my friend, you simply need to get a suitable stick to skewer the spider carcass on and then roast it on a fire!")
                player<Quiz>("What sort of stick and where would I get one?")
                npc<Neutral>("Well, I prefer to use a skewer stick, you can make one from a thatching spar using a machete. Or, if you're stuck, you could always use an arrow shaft, though they tend to be useless once you've finished eating the spider.")
                player<Happy>("Ok, thanks!")
            }
            option("I'd like to ask another question.") {
                questions(target) {
                    about(target)
                }
            }
            option<Neutral>("Sorry, I have to go.")
        }
    }
}

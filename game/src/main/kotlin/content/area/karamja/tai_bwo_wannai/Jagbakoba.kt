package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script

class Jagbakoba : Script {

    init {
        // https://runescape.wiki/w/Transcript:Jagbakoba
        npcOperate("Talk-to", "jagbakoba_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                npc<Angry>("Why, it should be clear to even the most ignorant of people that I am a fearless jungle hunter...out of my way you sanitised civilian!")
            }
        }
    }
}

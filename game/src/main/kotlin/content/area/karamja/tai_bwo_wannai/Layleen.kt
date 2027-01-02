package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

class Layleen : Script {

    init {
        // https://runescape.wiki/w/Transcript:Layleen
        npcOperate("Talk-to", "layleen_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                about(target)
            }
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Bored>("Oh, I just walk around a bit...I have to help my Mum and Dad a lot though because I'm still only young. I'd love to visit the mainland one day though and get out of this boring village.")
        questions(target) {
            about(target)
        }
    }
}

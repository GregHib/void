package content.area.karamja.tai_bwo_wannai

import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.questions
import content.area.karamja.tai_bwo_wannai.TaiBwoWannaiVillagers.Companion.talk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player

class Fanellaman : Script {

    init {
        // https://runescape.wiki/w/Transcript:Fanellaman
        npcOperate("Talk-to", "fanellaman_tai_bwo_wannai_*") { (target) ->
            talk(target) {
                about(target)
            }
        }
    }

    private suspend fun Player.about(target: NPC) {
        npc<Happy>("Ha, well I'm retired now, but in my heyday I was quite the expert fisherman! These days I just help out around the village where I can, my old bones don't allow me to do any more than that.")
        questions(target) {
            about(target)
        }
    }
}

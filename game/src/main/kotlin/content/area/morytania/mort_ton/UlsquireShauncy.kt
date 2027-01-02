package content.area.morytania.mort_ton

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

// https://oldschool.runescape.wiki/w/Transcript:Ulsquire_Shauncy?oldid=15095242
class UlsquireShauncy : Script {

    init {
        npcOperate("Talk-to", "ulsquire_shauncy_3") {
            npc<Happy>("Ah, hello again, what can I do for you now?")
            player<Happy>("Hello there.")
            npc<Happy>("Hello again! Many thanks for helping us to solve the riddle with the Shades, we can start to work now putting all those Shade spirits to rest and get a little bit of a reward to go along with it!")
        }
    }
}

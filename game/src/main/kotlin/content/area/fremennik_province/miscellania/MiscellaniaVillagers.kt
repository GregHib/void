package content.area.fremennik_province.miscellania

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

/**
 * https://runescape.wiki/w/Transcript:Einar
 */
class MiscellaniaVillagers : Script {

    init {
        npcOperate("Talk-to", "ragnar,einar,alrik,thorhild,halla,rannveig,thora,valgerd,broddi,ragnvald,skraeling_brown_shirt,skraeling_green_shirt") {
            player<Happy>("Hello.")
            npc<Neutral>(if (Kingdom.regent(this)) "Good day, Your Royal Highness." else "Good day.")
        }
    }
}

package content.area.asgarnia.falador

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.male

// TODO the Gaze of Saradomin and his quests
class SirTiffyCashien : Script {

    init {
        npcOperate("Talk-to", "sir_tiffy_cashien") {
            player<Happy>("Hello.")
            npc<Happy>("What ho, ${if (male) "sirrah" else "milady"}. Spiffing day for a walk in the park, what?") // TODO proper message
            choice {
                option<Quiz>("Can I buy some armours?") {
                    npc<Happy>("Of course, dontchaknow.") // TODO proper message
                    openShop(if (questCompleted("the_slug_menace")) "proselyte_temple_knight_armoury" else "initiate_temple_knight_armoury")
                }
                option<Neutral>("Goodbye.") {
                    npc<Happy>("Ta-ta for now!")
                }
            }
        }
    }
}

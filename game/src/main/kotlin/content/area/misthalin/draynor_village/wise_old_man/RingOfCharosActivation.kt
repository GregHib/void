package content.area.misthalin.draynor_village.wise_old_man

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Part of Garden of Tranquillity
 * Source: "Falador achievements" page of the RuneScape Wiki, January 2011
 */
class RingOfCharosActivation : Script {

    init {
        itemOnNPCOperate("ring_of_charos", "wise_old_man*") { (target) ->
            if (!questCompleted("garden_of_tranquillity")) {
                noInterest()
                return@itemOnNPCOperate
            }
            talkWith(target)
            npc<Quiz>("That's an interesting ring you have there. Would you like me to unlock its full power?") // TODO proper message
            choice {
                option<Happy>("Yes please.") {
                    if (inventory.replace("ring_of_charos", "ring_of_charos_a")) {
                        item("ring_of_charos_a", "The Wise Old Man activates your ring of charos.") // TODO proper message
                    }
                }
                option<Neutral>("No thanks.")
            }
        }
    }
}

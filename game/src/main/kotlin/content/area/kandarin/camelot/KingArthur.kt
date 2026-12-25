package content.area.kandarin.camelot

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

// TODO Merlin's Crystal and Holy Grail
class KingArthur : Script {

    init {
        npcOperate("Talk-to", "king_arthur_camelot_castle") {
            npc<Neutral>("Welcome to my court. I am King Arthur.")
            choice {
                option<Quiz>("So what are you doing in Gielinor?") {
                    npc<Neutral>("Well legend says we will return to Britain in its time of greatest need. But that's not for quite a while yet.")
                    npc<Neutral>("So we've moved the whole outfit here for now.")
                    npc<Happy>("We're passing the time in Gielinor!")
                }
                if (inventory.contains("poison_chalice")) {
                    option<Happy>("I've brought you a drink.") {
                        // TODO proper message
                        chalice()
                    }
                }
                option<Neutral>("Thank you very much.")
            }
        }

        itemOnNPCOperate("poison_chalice", "king_arthur_camelot_castle") { (target) ->
            talkWith(target)
            chalice()
        }
    }

    private suspend fun Player.chalice() {
        if (!inventory.remove("poison_chalice")) {
            return
        }
        set("la_morte_darthur_task", true)
        npc<Neutral>("I don't think I'll be drinking that, but thank you for the thought.") // TODO proper message
    }
}

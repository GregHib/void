package content.area.fremennik_province.rellekka

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Lalli : Script {

    init {
        // https://runescape.wiki/w/Transcript:Lalli
        npcOperate("Talk-to", "lalli_rellekka") {
            player<Neutral>("Hello there.")
            if (!questCompleted("fremennik_trials")) {
                npc<Angry>("Bah! Puny humans always try steal Lallis' golden apples! You go away now!")
                player<Confused>("Uh.... okay...")
                return@npcOperate
            }
            npc<Laugh>("Ha! Stupid human! You no get any golden apples! Even though me much like stone soup!")
            player<Quiz>("Can I please have some more golden wool?")
            npc<Neutral>("Me will sell you some golden wool, but me not sell you any golden apples!")
            player<Quiz>("How much for the golden wool?")
            npc<Neutral>("Me want 1000 coins! You pay or go!")
            choice {
                option("Pay") {
                    buyFleece()
                }
                option("Don't pay") {
                    npc<Angry>("You no pay, then you go! You no get any golden apples!")
                }
            }
        }
    }

    private suspend fun Player.buyFleece() {
        inventory.transaction {
            remove("coins", 1000)
            add("golden_fleece")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                player<Happy>("Is that all? Here you go!")
                npc<Laugh>("Ha! Stupid human think he buy golden apples, but actually get stupid wool! Hahaha!")
            }
            is TransactionError.Full -> npc<Laugh>("Stupid human not got room to carry apple anyway.")
            else -> {
                message("You can not afford that.")
                player<Sad>("I don't have that much cash on me...")
                npc<Angry>("Well stupid bad trade human don't get no wool then! Or any golden apples!")
            }
        }
    }
}

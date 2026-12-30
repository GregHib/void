package content.area.kandarin.ardougne

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Marion : Script {

    init {
        npcOperate("Talk-to", "marion") {
            npc<Happy>("Hi, what can I get you?") // TODO proper message
            choice {
                option<Quiz>("What have you got?") {
                    // TODO proper message
                    npc<Happy>("We've got skewered kebabs for 25 coins each. Would you like one?") // TODO proper message
                    choice {
                        option<Happy>("Yes please.") {
                            buyKebab()
                        }
                        option<Neutral>("No thanks.")
                    }
                }
                option<Neutral>("Nothing, thanks.")
            }
        }
    }

    // Price: "Skewered kebab" page of the RuneScape Wiki, January 2011
    private suspend fun Player.buyKebab() {
        inventory.transaction {
            remove("coins", 25)
            add("skewered_kebab")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                set("dont_eat_the_pointy_bit_task", true)
                message("You buy a skewered kebab.") // TODO proper message
            }
            is TransactionError.Full -> inventoryFull()
            else -> npc<Sad>("You don't seem to have enough money.") // TODO proper message
        }
    }
}

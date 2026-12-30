package content.area.karamja.shilo_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Seravel : Script {

    init {
        npcOperate("Talk-to", "seravel_shilo_village") {
            player<Neutral>("Hello.")
            npc<Happy>("Hello Bwana. Are you interested in buying a ticket for the 'Lady of the Waves'?")
            choice {
                option<Happy>("Yes, that sounds great!") {
                    buyTicket()
                }
                option<Quiz>("Tell me more about the ship.") {
                    npc<Neutral>("It's a ship that can take you to either Port Sarim or Port Khazard. The ship lies west of Shilo Village and south of Cairn Island.")
                    npc<Quiz>("The tickets cost 25 Gold Pieces. Would you like to purchase a ticket Bwana?")
                    choice {
                        option<Happy>("Yes, that sounds great!") {
                            buyTicket()
                        }
                        option<Neutral>("No thanks.") {
                            npc<Neutral>("Fair enough Bwana, let me know if you change your mind.")
                        }
                    }
                }
                option<Neutral>("No thanks.") {
                    npc<Neutral>("Fair enough Bwana, let me know if you change your mind.")
                }
            }
        }
    }

    private suspend fun Player.buyTicket() {
        inventory.transaction {
            remove("coins", 25)
            add("ship_ticket")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> npc<Happy>("Great, nice doing business with you.")
            is TransactionError.Full -> npc<Sad>("Sorry Bwana, you don't have enough space. Come back when you do!")
            else -> npc<Sad>("Sorry Bwana, you don't have enough money. Come back when you have 25 gold pieces.")
        }
    }
}

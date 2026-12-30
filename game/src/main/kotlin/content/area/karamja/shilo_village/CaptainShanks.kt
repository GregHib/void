package content.area.karamja.shilo_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.type.Tile

class CaptainShanks : Script {

    init {
        npcOperate("Talk-to", "captain_shanks") {
            npc<Happy>("Hello there shipmate! I sail to Khazard Port and to Port Sarim. Where are you bound?")
            if (!inventory.contains("ship_ticket") && !buyTicket()) {
                return@npcOperate
            }
            choice {
                option<Neutral>("Khazard Port please.") {
                    sail(Tile(2676, 3170))
                    set("thank_you_madam_task", true)
                }
                option<Neutral>("Port Sarim please.") {
                    sail(Tile(3041, 3193))
                }
                option<Neutral>("Nowhere just at the moment thanks.") {
                    npc<Neutral>("Very well then me old shipmate, just let me know if you change your mind.")
                }
            }
        }
    }

    private suspend fun Player.buyTicket(): Boolean {
        npc<Quiz>("I see you don't have a ticket. Shall we say 25 gold pieces?") // TODO price aboard is unknown
        var bought = false
        choice {
            option<Neutral>("Yes, I'll buy a ticket.") {
                inventory.transaction {
                    remove("coins", 25)
                    add("ship_ticket")
                }
                when (inventory.transaction.error) {
                    TransactionError.None -> {
                        npc<Happy>("It's a good deal and no mistake. Here you go, here's your ticket.")
                        npc<Happy>("Ok, now you have your ticket, do you want to sail anywhere?")
                        bought = true
                    }
                    is TransactionError.Full -> npc<Sad>("Sorry me old ship mate, you don't have enough space for a ticket. Come back later.")
                    else -> npc<Sad>("Sorry me old ship mate, you seem to be financially challenged. Come back when your coffers are full!")
                }
            }
            option<Neutral>("No thanks, not just at the moment.") {
                npc<Neutral>("Very well then me old shipmate, just let me know if you change your mind.")
            }
        }
        return bought
    }

    private suspend fun Player.sail(tile: Tile) {
        if (!inventory.remove("ship_ticket")) {
            return
        }
        open("fade_out")
        delay(4)
        tele(tile)
        open("fade_in")
        message("The ship arrives and you step ashore.") // TODO proper message
    }
}

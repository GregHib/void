package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.bank.pin.openBank
import content.entity.player.bank.pin.openCollection
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player

class Jade : Script {

    init {
        npcApproach("Talk-to", "jade") {
            approachRange(2)
            npc<Quiz>("Greetings warrior, how may I help you?")
            menu()
        }

        npcApproach("Bank", "jade") {
            approachRange(2)
            openBank()
        }

        npcApproach("Collect", "jade") {
            approachRange(2)
            openCollection()
        }
    }

    private suspend fun Player.menu(asked: Boolean = false) {
        choice("What would you like to say?") {
            option("I'd like to access my bank account, please.") {
                openBank()
            }
            option("I'd like to check my PIN settings.") {
                open("bank_pin_settings")
            }
            option("I'd like to see my collection box.") {
                openCollection()
            }
            option("I'd like to see my Returned Items box.") {
                open("returned_items")
            }
            if (!asked) {
                option<Quiz>("How long have you worked here?") {
                    npc<Happy>("Oh ever since the Guild opened. I like it here.")
                    player<Quiz>("Why's that?")
                    npc<Happy>("Well.. what with all these warriors around, there's not much chance of my bank being robbed is there!")
                    menu(asked = true)
                }
            }
        }
    }
}

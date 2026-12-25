package content.area.kandarin.catherby

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Idle
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * https://runescape.wiki/w/Transcript:Harry
 */
class Harry : Script {

    init {
        npcOperate("Talk-to", "harry") {
            npc<Neutral>("Welcome! You can buy Fishing equipment at my store. We'll also give you a good price for any fish that you catch.")
            val fishless = inventory.contains("fishbowl_water") || inventory.contains("fishbowl_seaweed")
            choice {
                option("Let's see what you've got, then.") {
                    openShop("harrys_fishing_shop")
                }
                if (fishless) {
                    option<Neutral>("Can I get a fish for this bowl?") {
                        fish()
                    }
                }
                if (fishless || hasPetFish()) {
                    option<Neutral>("Do you have any fish food?") {
                        food()
                    }
                }
                option("Sorry, I'm not interested.")
            }
        }
    }

    private suspend fun Player.fish() {
        if (!inventory.contains("fishbowl_seaweed")) {
            npc<Neutral>("Sorry, you need to put some seaweed into the bowl first.")
            player<Idle>("Seaweed?")
            npc<Neutral>("Yes, the fish seem to like it. Come and see me when you have put some in the bowl.")
            return
        }
        npc<Happy>("Yes, you can. I can see that you have a nicely filled fishbowl there to use, and you can catch a fish from my aquarium if you want. You will need a special net to do this though - I sell them for 10 gold.")
        choice {
            option<Neutral>("I'll take it.") {
                buyNet()
            }
            option<Idle>("No, thanks; later, maybe.")
        }
    }

    private suspend fun Player.buyNet() {
        inventory.transaction {
            remove("coins", 10)
            add("tiny_net")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                npc<Happy>("Here you go.")
                message("Harry sells you a tiny net.")
            }
            is TransactionError.Full -> {
                npc<Neutral>("Here you... oh.")
                noSpace()
            }
            else -> npc<Neutral>("Well, I'll be happy to give you the net once you have the cash, but not before!")
        }
    }

    private suspend fun Player.food() {
        npc<Neutral>("Sorry, I'm all out. I used up the last of it feeding the fish in the aquarium. I have some empty boxes, though - they have the ingredients written on the back.")
        npc<Idle>("I'm sure if you pick up a pestle and mortar you will be able to make your own.")
        if (!inventory.add("empty_box_fish")) {
            noSpace() // TODO proper message
            return
        }
        npc<Happy>("Here. I can hardly charge you for an empty box.")
        if (hasPetFish()) {
            npc<Happy>("Take good care of that fish!")
        }
    }

    private suspend fun Player.noSpace() {
        npc<Neutral>("Well, you don't seem to have any free space for this right now. Come back later when you do.")
    }

    private fun Player.hasPetFish() = inventory.contains("fishbowl_blue") || inventory.contains("fishbowl_green") || inventory.contains("fishbowl_red")
}

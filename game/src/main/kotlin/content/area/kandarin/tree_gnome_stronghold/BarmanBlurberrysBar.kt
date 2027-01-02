package content.area.kandarin.tree_gnome_stronghold

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.an
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class BarmanBlurberrysBar : Script {

    init {
        npcOperate("Talk-to", "barman_tree_gnome_stronghold") {
            npc<Happy>("Good day to you. What can I get you to drink?")
            choice {
                if (quest("alfred_grimhands_barcrawl") == "signatures" && !containsVarbit("barcrawl_signatures", "fire_toad_blast")) {
                    option<Neutral>("I'm trying to do Alfred Grimhand's barcrawl.") {
                        npc<Neutral>("Oh, another silly human come to have his mind melted? You should take that barcrawl card to Blurberry - he always likes to serve the Fire Toad Blast himself!")
                        player<Neutral>("Um... thanks?!")
                    }
                }
                option<Quiz>("What do you have?") {
                    npc<Happy>("Here, take a look at our menu.")
                    openShop("blurberrys_bar")
                }
                option("Can I buy some ingredients?") {
                    player<Neutral>("I was just wanting to buy a cocktail ingredient actually.")
                    npc<Quiz>("Sure thing, what did you want?")
                    choice {
                        option<Neutral>("A lemon.") { buy("lemon") }
                        option<Neutral>("An orange.") { buy("orange") }
                        option<Neutral>("A cocktail shaker.") { buy("cocktail_shaker") }
                        option("Nothing thanks.") {
                            player<Neutral>("Actually nothing thanks.")
                        }
                    }
                }
            }
        }
    }

    private suspend fun Player.buy(item: String) {
        npc<Neutral>("20 coins please.")
        inventory.transaction {
            remove("coins", 20)
            add(item)
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                val name = ItemDefinitions.get(item).name.lowercase()
                message("You buy${name.an()} $name.") // TODO proper message
            }
            is TransactionError.Full -> inventoryFull()
            else -> player<Sad>("I don't have enough money with me.") // TODO proper message
        }
    }
}

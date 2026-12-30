package content.area.misthalin.varrock

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Apothecary : Script {

    init {
        npcOperate("Talk-to", "apothecary") {
            npc<Neutral>("I am the Apothecary. I brew potions. Do you need anything specific?")
            choice {
                option<Quiz>("Can you make a strength potion?") {
                    strengthPotion()
                }
                option<Quiz>("Do you know a potion to make hair fall out?") {
                    npc<Neutral>("I do indeed. I gave it to my mother. That's why I now live alone.")
                }
                option<Quiz>("Have you got any good potions to give away?") {
                    npc<Neutral>("Sorry, charity is not my strong point.")
                }
            }
        }
    }

    // Source: "Apothecary" page of the RuneScape Wiki, January 2011
    private suspend fun Player.strengthPotion() {
        val amount = minOf(inventory.count("limpwurt_root"), inventory.count("red_spiders_eggs"))
        if (amount == 0) {
            npc<Neutral>("Yes, but the ingredients are a little hard to find. If you ever get them I will make it for you, for a fee.")
            player<Quiz>("So what are the ingredients?")
            npc<Neutral>("You'll need to find the eggs of the deadly red spider and a limpwurt root.")
            npc<Neutral>("Oh and you'll have to pay me 5 coins.")
            player<Neutral>("Ok, I'll look out for them.")
            return
        }
        npc<Neutral>("Certainly, just hand over the ingredients and 5 coins.")
        val affordable = minOf(amount, inventory.count("coins") / POTION_PRICE)
        if (affordable == 0) {
            player<Sad>("I don't have enough money.") // TODO proper message
            return
        }
        val made = inventory.transaction {
            remove("limpwurt_root", affordable)
            remove("red_spiders_eggs", affordable)
            remove("coins", affordable * POTION_PRICE)
            add("strength_potion_4", affordable)
        }
        if (!made) {
            return
        }
        statement("You hand over the ingredients and money. The Apothecary gives you a potion.") // TODO proper message
        set("double_strength_weaksauce_task", true)
    }

    private companion object {
        const val POTION_PRICE = 5
    }
}

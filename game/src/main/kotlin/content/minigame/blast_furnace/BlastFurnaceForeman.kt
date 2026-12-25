package content.minigame.blast_furnace

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.items
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * Sells the blast fusion hammer once While Guthix Sleeps is complete, and buys unused ones back for the same price.
 * https://runescape.wiki/w/Blast_fusion_hammer?oldid=3807417
 * https://runescape.wiki/w/Transcript:Blast_Furnace_Foreman
 */
class BlastFurnaceForeman : Script {

    private val price = 1_000_000

    init {
        npcOperate("Talk-to", "blast_furnace_foreman") {
            // TODO explaining and paying for the use of the blast furnace
            npc<Angry>("You! Get to work!")
            if (!questCompleted("while_guthix_sleeps")) {
                return@npcOperate
            }
            choice {
                option("Ask about dragon metal.") {
                    dragonMetal()
                }
                option<Neutral>("Okay.")
            }
        }

        itemOnNPCOperate("blast_fusion_hammer", "blast_furnace_foreman") { (target) ->
            talkWith(target)
            tradeIn()
        }
    }

    private suspend fun Player.dragonMetal() {
        player<Quiz>("What would dragon metal be useful for?")
        npc<Neutral>("Well, I guess if you could find a furnace hot enough and a hammer hot enough, you could probably make it into some effective personal armour.")
        npc<Neutral>("I'm afraid I can't offer any advice on the furnace, but I may be able to help out with the hammer.")
        player<Quiz>("Oh, really?")
        npc<Neutral>("Yes, you'll need very high heat resistance to work with difficult materials. I've got a very special type of hammer, which I hold back for experienced smiths - I call it the blast fusion hammer.")
        npc<Neutral>("It's very hard-wearing and of the utmost quality.")
        player<Quiz>("And, I suppose, very expensive?")
        npc<Neutral>("Quality doesn't come cheap, my friend.")
        hammers()
    }

    private suspend fun Player.hammers() {
        choice {
            option<Quiz>("How much is a hammer?") {
                npc<Neutral>("It costs 1,000,000 coins.")
                choice {
                    option("Buy blast fusion hammer: 1,000,000 (1M) coins.") {
                        buy()
                    }
                    option<Neutral>("I'll leave it for now, thanks.")
                }
            }
            option<Neutral>("I want to trade in my hammer and get some money back.") {
                npc<Neutral>("No problem. Just hand me the hammer you want to return and I'll tell you how much I can give you back.")
                player<Quiz>("I just, er, use the hammer on you and we'll agree a price, yes?")
                npc<Happy>("Exactly!")
            }
            option<Quiz>("How come you have such a hammer in the first place?") {
                npc<Neutral>("An interesting question, which, I'm sorry to say, I can't answer. Top secret dwarven technological and industrial secrets, you see.")
                player<Happy>("Oh, sounds exciting. Come on, you can tell me...")
                npc<Neutral>("Oh, okay, but keep it to yourself.")
                player<Neutral>("Will do.")
                npc<Neutral>("Very well. Us dwarves have been working on a series of very important metallurgical experiments. We found some quite interesting rock formations, in a place that shall remain nameless,")
                npc<Neutral>("and our experiments developed and evolved until we came up with the blast fusion hammer. The hammer is capable of working even the strongest and most magical of metals!")
            }
            option("What would dragon metal be useful for?") {
                dragonMetal()
            }
            option<Neutral>("Okay, thanks.")
        }
    }

    private suspend fun Player.buy() {
        inventory.transaction {
            remove("coins", price)
            add("blast_fusion_hammer")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> item("blast_fusion_hammer", "You hand over 1,000,000 coins for the blast fusion hammer.")
            is TransactionError.Full -> inventoryFull()
            else -> npc<Neutral>("You don't have enough money to buy a blast fusion hammer, come back when you can afford one.")
        }
    }

    private suspend fun Player.tradeIn() {
        npc<Quiz>("For that hammer I can offer you 1,000,000 coins for the trade-in. Do you accept?")
        choice {
            option<Neutral>("Yes, I'll take your offer.") {
                val success = inventory.transaction {
                    remove("blast_fusion_hammer")
                    add("coins", price)
                }
                if (!success) {
                    inventoryFull()
                    return@option
                }
                items("blast_fusion_hammer", "coins", "You hand over the blast fusion hammer and receive 1,000,000 coins.")
            }
            option<Neutral>("Sorry, I'll keep hold of the hammer for now.")
        }
    }
}

package content.area.kandarin.ardougne

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class SilkMerchant : Script {

    init {
        npcOperate("Talk-to", "silk_merchant_ardougne") {
            if (!inventory.contains("silk")) {
                npc<Neutral>("I buy silk. If you ever want to sell any silk, bring it here.")
                return@npcOperate
            }
            if (hasClock("silk_stall_thief")) {
                npc<Angry>("Do you really think I'm going to buy something you have just stolen from me? Guards! Guards!") // TODO proper message
                return@npcOperate
            }
            choice {
                option<Happy>("Hello. I have some fine silk from Al-Kharid to sell to you.") {
                    npc<Quiz>("Ah, I may be interested in that. What sort of price were you looking at per piece of silk?")
                    haggle()
                }
                option<Neutral>("Sorry, I don't have any silk.")
            }
        }

        npcOperate("Sell-silk-for-20gp", "silk_merchant_ardougne") {
            sell(20)
        }
    }

    private suspend fun Player.haggle() {
        choice {
            option<Neutral>("20 coins.") {
                npc<Happy>("That price is fine by me! Hand over your silk.")
                sell(20)
            }
            option<Neutral>("30 coins.") {
                npc<Neutral>("30? How about 25?") // TODO proper message
                choice {
                    // TODO proper messages
                    option<Neutral>("Ok, I guess 25 will do.") {
                        sell(25)
                    }
                    option<Neutral>("No, that is not enough.")
                }
            }
            option<Neutral>("120 coins.") {
                npc<Neutral>("You'll never get that much for it. I'll be generous and give you 50 for it.")
                choice {
                    option<Neutral>("Ok, I guess 50 will do.") {
                        sell(50)
                    }
                    option<Neutral>("I'll give it to you for 60.") {
                        npc<Neutral>("You drive a hard bargain, but I guess that will have to do.")
                        sell(60)
                        set("silky_smooth_task", true)
                    }
                    option<Neutral>("No, that is not enough.")
                }
            }
            option<Neutral>("200 coins.") {
                npc<Angry>("Don't be ridiculous! That is far too much. You insult me with that price.") // TODO proper message
            }
        }
    }

    private fun Player.sell(price: Int) {
        val count = inventory.count("silk")
        if (count == 0) {
            return
        }
        inventory.transaction {
            remove("silk", count)
            add("coins", count * price)
        }
    }
}

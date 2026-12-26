package content.skill.cooking.brewing

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Idle
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.member.ghosts_ahoy.checkGhostspeak
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

/**
 * https://oldschool.runescape.wiki/w/Transcript:Blandebir
 * https://oldschool.runescape.wiki/w/Transcript:Metarialus
 */
class Brewers : Script {

    init {
        npcOperate("Talk-to", "blandebir_keldagrim") {
            player<Quiz>("Hello, I wonder if you could help me on this whole brewing thing...")
            npc<Quiz>("I might be able to - what do you need to know?")
            questions("coins")
        }

        npcOperate("Talk-to", "metarialus") {
            player<Quiz>("Hello, I wonder if you could help me on this whole brewing thing...")
            if (!checkGhostspeak()) {
                return@npcOperate
            }
            npc<Quiz>("I might be able to - what do you need to know?")
            questions("ecto_token")
        }

        itemOnNPCOperate("empty_pot", "blandebir_keldagrim") {
            buyYeast("coins")
        }

        itemOnNPCOperate("empty_pot", "metarialus") {
            if (checkGhostspeak()) {
                buyYeast("ecto_token")
            }
        }
    }

    private suspend fun Player.questions(currency: String) {
        choice {
            option<Quiz>("How do I brew ales?") {
                npc<Neutral>("Well first off you need to fill the vat with water - two bucketfuls should do the trick. Then you'll need to put in two handfuls of barley malt - that's roasted barley by the way.")
                npc<Neutral>("After that you'll be putting your main ingredient in - this will decide which ale it is you're brewing. There should be some good guides around with recipes in.")
                npc<Neutral>("Lastly you pour a pot full of ale yeast in, which'll start it off fermenting. Then all you have to do is wait for the good stuff.")
                questions(currency)
            }
            option<Quiz>("How do I brew cider?") {
                npc<Neutral>("First you'll need some apples. You'll need to crush them using this cider-press - four apples should make a full bucket of apple-mush. Take four buckets of mush and fill up the vat.")
                npc<Neutral>("After that you pour a pot full of ale yeast in, which'll start it off fermenting. Then all you have to do is wait for the good stuff.")
                questions(currency)
            }
            option<Quiz>("What do I do once my ale has matured?") {
                npc<Neutral>("Well, once you've got a full vat of the good stuff, just turn the valve and your barrel will fill up with eight pints of whatever your chosen tipple is. Mind it's an empty barrel, though.")
                questions(currency)
            }
            option<Quiz>("Do you have any spare ale yeast?") {
                buyYeast(currency)
                questions(currency)
            }
            option<Neutral>("That's all I need to know, thanks.")
        }
    }

    private suspend fun Player.buyYeast(currency: String) {
        val coins = currency == "coins"
        val cost = if (coins) 25 else 5
        val money = if (coins) "money" else "ectotokens"
        val price = if (coins) "25GP" else "5 ectotokens"
        if (coins) {
            npc<Happy>("Well, as a matter of fact I do, although I wouldn't describe it as spare. This ale yeast I've got is the best money can buy, but if you've got a pot I'll fill it for you for 25GP - very cheap as it happens.")
        } else {
            npc<Happy>("Well, as a matter of fact I do, although I wouldn't describe it as spare. This ale yeast I've got is the best you can get - if you've got a pot I'll fill it for you for 5 ectotokens. Coins are of no use to me.")
        }
        val pot = inventory.contains("empty_pot")
        val afford = inventory.contains(currency, cost)
        when {
            !pot && !afford -> player<Sad>("I don't have an empty pot, or enough $money I'm afraid.")
            !pot -> player<Sad>("I don't have an empty pot I'm afraid.")
            !afford -> player<Sad>("I don't have enough $money I'm afraid.")
            else -> choice {
                option<Happy>("That's a good deal - please fill my pot with ale yeast for $price.") {
                    inventory.transaction {
                        remove(currency, cost)
                        replace("empty_pot", "ale_yeast")
                    }
                }
                option<Idle>("No, that's too much I'm afraid.")
            }
        }
    }
}

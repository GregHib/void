package content.area.fremennik_province.keldagrim

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.items
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

/**
 * https://runescape.wiki/w/Transcript:Hirko
 */
class Hirko : Script {

    init {
        npcOperate("Talk-to", "hirko") {
            npc<Happy>("Hello there!")
            player<Quiz>("Hello, what's in those boxes?")
            npc<Happy>("Aha, interested in my crossbows are you?")
            player<Quiz>("Are they any good?")
            npc<Neutral>("They're dwarven engineering at its best. If you've got enough skill in crafting, smithing and fletching, you can even make them yourself. You can buy some of the parts here and make the rest yourself.")
            choice {
                option<Quiz>("How do I make one for myself?") {
                    explainCrossbows()
                }
                option<Quiz>("What about ammo?") {
                    explainAmmo()
                }
                option("Thanks for telling me. Bye!") {
                    goodbye()
                }
            }
        }
    }

    private suspend fun Player.explainCrossbows() {
        npc<Neutral>("Well, firstly you'll need to chop yourself some wood, then use a knife on the wood to whittle out a nice crossbow stock like these here.")
        player<Neutral>("Wood fletched into stock... check.")
        npc<Neutral>("Then get yourself some metal and a hammer and smith yourself some limbs for the bow, mind that you use the right metals and woods though as some wood is too light to use with some metal and vice versa.")
        player<Quiz>("Which goes with which?")
        npc<Neutral>("Wood and Bronze as they're basic materials, Oak and Blurite, Willow and Iron, Steel and Teak, Mithril and Maple, Adamantite and Mahogany and finally Runite and Yew.")
        player<Quiz>("Ok, so I have my stock and a pair of limbs... what now?")
        npc<Neutral>("Simply take a hammer and smack the limbs firmly onto the stock. You'll then need a string, only they're not the same as normal bows. You'll need to dry some large animal's meat to get sinew, then spin that on a spinning")
        npc<Neutral>("wheel, it's the only thing we've found to be strong enough for a crossbow.")
        choice {
            option<Quiz>("What about magic logs?") {
                npc<Neutral>("Well.. I don't rightly know... us dwarves don't work with magic, we prefer gold and rock. Much more stable. I guess you could ask the humans at the rangers guild to see if they can do something but I don't want")
                npc<Neutral>("anything to do with it!")
                goodbye()
            }
            option("Thanks for telling me. Bye!") {
                goodbye()
            }
        }
    }

    private suspend fun Player.explainAmmo() {
        npc<Neutral>("You can smith yourself lots of different bolts, don't forget to flight them with feathers like you do arrows though. You can poison any untipped bolt but there's also the option of tipping them with gems then")
        npc<Neutral>("enchanting them with runes. This can have some pretty powerful effects.")
        player<Sad>("Oh my poor bank, how will I store all those?!")
        npc<Happy>("Don't you worry, I have just the thing here, a bolt pouch designed specially for holding 4 different types of crossbow bolt.")
        player<Quiz>("Wow, how much?")
        if (ownsItem("bolt_pouch")) {
            npc<Quiz>("Hmm... didn't I see you down here buying one the other day? You can only have one at a time I'm afraid.")
            return
        }
        npc<Neutral>("Well let's see now... for you? 1500 gold pieces should do the trick.")
        choice("Would you like to buy a pouch?") {
            option<Happy>("Yes I'll pay the 1500gp.") {
                npc<Neutral>("Hand it over then.")
                buyPouch()
            }
            option("Thanks for telling me. Bye!") {
                goodbye()
            }
        }
    }

    private suspend fun Player.buyPouch() {
        inventory.transaction {
            remove("coins", 1500)
            add("bolt_pouch")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> items("bolt_pouch", "coins", "You hand over your gold and receive a well made leather pouch.")
            is TransactionError.Full -> player<Sad>("Oh, I don't have enough inventory space.")
            else -> {
                player<Sad>("Oh, I don't have that much on me.")
                npc<Neutral>("Best go make some money then, shouldn't take you too long.")
            }
        }
    }

    private suspend fun Player.goodbye() {
        player<Happy>("Thanks for telling me. Bye!")
        npc<Happy>("Take care, straight shooting.")
    }
}

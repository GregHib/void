package content.minigame.blast_furnace

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import java.util.concurrent.TimeUnit

/**
 * Explains the furnace and lets players without level 60 Smithing pay to use it.
 * https://runescape.wiki/w/Transcript:Blast_Furnace_Foreman
 */
class BlastFurnaceForeman : Script {

    init {
        npcOperate("Talk-to", "blast_furnace_foreman") {
            npc<Angry>("You! Get to work!")
            choice {
                option<Quiz>("What?") {
                    npc<Neutral>("You are here to help work the blast furnace, aren't you?")
                    about()
                }
                if (questCompleted("while_guthix_sleeps")) {
                    option("Ask about dragon metal.") {
                        dragonMetal()
                    }
                }
                option<Neutral>("Okay.")
            }
        }

        itemOnNPCOperate("blast_fusion_hammer", "blast_furnace_foreman") { (target) ->
            talkWith(target)
            tradeIn()
        }
    }

    private suspend fun Player.about() {
        choice {
            option<Quiz>("What's the blast furnace?") {
                npc<Happy>("The blast furnace is the pinnacle of dwarven metal-processing! Ore goes in the top and comes out as metal bars almost at once! And it's so efficient it only takes half as much coal to purify it as a regular furnace.")
                npc<Neutral>("But we've got a bit of a labour shortage at the moment, which is why I have to rely on immigrant workers to keep the furnace going. So, are you here to start work?")
                choice {
                    howToHelp()
                    smeltOre()
                    someOtherTime()
                }
            }
            howToHelp()
            smeltOre()
            someOtherTime()
        }
    }

    private fun ChoiceOption.howToHelp() {
        option<Quiz>("How can I help work the blast furnace?") {
            npc<Neutral>("The blast furnace will only work if there is a group of people keeping it going. Let me explain...")
            open("blast_furnace_plan")
            flash(null, "stove")
            npc<Neutral>("Firstly, the stove needs to be kept filled with coal. If this runs out the furnace will not work.")
            flash("stove", "pump")
            npc<Neutral>("Secondly, someone needs to operate the pump that keeps the hot air blast circulating through the furnace.")
            flash("pump", "gauge")
            npc<Neutral>("Thirdly, someone needs to keep an eye on the temperature gauge. They should tell the pumper to start or stop so that the temperature stays in the right range.")
            flash("gauge", "cogs")
            npc<Neutral>("Lastly, someone needs to be on the pedals to power the conveyor belt that puts ore into the furnace.")
            flash("cogs", null)
            npc<Neutral>("Someone will also need to be on standby with a hammer in case the machine breaks!")
            npc<Neutral>("While that's going, anyone else can put their ore on the conveyor belt to have it smelted.")
            close("blast_furnace_plan")
            choice {
                option<Quiz>("So what do I get out of it?") {
                    npc<Happy>("Keeping the furnace going is valuable experience in itself!")
                    npc<Neutral>("Keeping the stove alight will train your Firemaking, working the pump will train your Strength, pedalling the conveyor belt will train your Agility and repairing the furnace will train Crafting.")
                    npc<Neutral>("Plus, everyone working the furnace will get a bit of experience in Smithing whenever anyone smelts ore in it.")
                    choice {
                        notPaid()
                        getToWork()
                        someOtherTime()
                    }
                }
                getToWork()
                someOtherTime()
            }
        }
    }

    /**
     * Moves the flashing cross on the plan [from] one station [to] the next
     */
    private fun Player.flash(from: String?, to: String?) {
        if (from != null) {
            interfaces.sendAnimation("blast_furnace_plan", from, "blast_furnace_plan_flash_off")
        }
        if (to != null) {
            interfaces.sendAnimation("blast_furnace_plan", to, "blast_furnace_plan_flash")
        }
    }

    private fun ChoiceOption.notPaid() {
        option<Quiz>("So I don't actually get paid then?") {
            npc<Angry>("I offer you the privilege of working on the greatest example of dwarven engineering and you want to be PAID?")
            npc<Neutral>("If you co-operate with a group of people you can all get your smelting done pretty quickly. Or perhaps some humans who need to do some smelting will pay you, since you humans are all so obsessed with money.")
            choice {
                getToWork()
                someOtherTime()
                option<Angry>("No wonder you have a labour shortage if you don't pay<br>your workers!") {
                    npc<Neutral>("What would be the point of making money if I gave it all away to menial workers?")
                    npc<Neutral>("I mean... Money isn't important! What about the greater glory of dwarven engineering? What about the satisfaction of helping others? What about the XP?")
                    choice {
                        getToWork()
                        someOtherTime()
                    }
                }
            }
        }
    }

    private fun ChoiceOption.getToWork() {
        option<Happy>("Okay, I'll get to work.") {
            npc<Happy>("Splendid!")
        }
    }

    private fun ChoiceOption.someOtherTime() {
        option<Neutral>("Maybe some other time.") {
            npc<Angry>("Well if you're not here to work, go hang around somewhere else!")
        }
    }

    private fun ChoiceOption.smeltOre() {
        option<Quiz>("Can I use the furnace to smelt ore?") {
            npc<Neutral>("You can, although you'll need to find some people to work it for you as well. But the furnace is very delicate so I charge a fee for anyone who doesn't have level 60 smithing.")
            if (levels.getMax(Skill.Smithing) >= 60) {
                player<Happy>("I have level 60!")
                npc<Neutral>("A human has level 60 smithing? How extraordinary!")
                npc<Neutral>("Feel free to use the furnace. Remember, you only need half as much coal as with a regular furnace.")
                return@option
            }
            player<Neutral>("I don't have level 60.")
            npc<Neutral>("Hmm, well, I'll let you use the furnace if you want, but you must pay a fee of 2,500 coins.")
            choice {
                option("Okay.") {
                    player<Neutral>("Okay, here you are.")
                    if (!pay(2500)) {
                        npc<Quiz>("Where?")
                        player<Neutral>("Actually I don't have enough money on me.")
                        npc<Neutral>("Well go get it then.")
                        return@option
                    }
                    npc<Neutral>("Okay, you can use the furnace for ten minutes. Remember, you only need half as much coal as with a regular furnace.")
                }
                someOtherTime()
                if (equipped(EquipSlot.Ring).id == "ring_of_charos_a") {
                    option("[Charm] How about I give you 1250 coins and I work<br>extra hard?") {
                        player<Quiz>("How about I give you 1250 coins and I work extra hard?")
                        npc<Neutral>("You'll have to work hard enough for two humans if I agree...")
                        player<Happy>("Oh, three humans, easily!")
                        npc<Neutral>("Well, okay then - 1250GP it is.")
                        if (!pay(1250)) {
                            player<Neutral>("Actually I don't have enough money on me.")
                            npc<Angry>("Well why did you try and haggle with me then? You'd better go and get some - you're not using the blast furnace for free.")
                            return@option
                        }
                        npc<Neutral>("Okay, you can use the furnace for ten minutes. Remember, you only need half as much coal as with a regular furnace. And I want to see you doing the work of four humans!")
                    }
                }
            }
        }
    }

    /**
     * Lasts ten minutes or until logging out
     */
    private fun Player.pay(coins: Int): Boolean {
        if (!inventory.remove("coins", coins)) {
            return false
        }
        start("blast_furnace_paid", TimeUnit.MINUTES.toTicks(10))
        AuditLog.event(this, "blast_furnace_paid", coins)
        return true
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
        choice {
            option<Quiz>("How much is a hammer?") {
                npc<Neutral>("It costs 1,000,000 coins.")
                choice {
                    option("Buy blast fusion hammer: 1,000,000 (1M) coins.") {
                        buyHammer()
                    }
                    option("I'll leave it for now, thanks.") {
                        message("You decide against making a purchase.")
                    }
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
                player<Happy>("Will do.")
                npc<Neutral>("Very well. Us dwarves have been working on a series of very important metallurgical experiments. We found some quite interesting rock formations, in a place that shall remain nameless,")
                npc<Neutral>("and our experiments developed and evolved until we came up with the blast fusion hammer. The hammer is capable of working even the strongest and most magical of metals!")
            }
            option("Okay, thanks.") {
                player<Happy>("Okay, thanks.")
            }
        }
    }

    private suspend fun Player.buyHammer() {
        inventory.transaction {
            remove("coins", HAMMER_PRICE)
            add("blast_fusion_hammer")
        }
        when (inventory.transaction.error) {
            TransactionError.None -> {
                AuditLog.event(this, "blast_fusion_hammer_bought", HAMMER_PRICE)
                item("blast_fusion_hammer", "You hand over 1,000,000 coins for the blast fusion hammer.")
            }
            is TransactionError.Full -> npc<Neutral>("You don't have enough room to carry a hammer.") // TODO proper message
            else -> npc<Neutral>("You don't have enough money to buy a blast fusion hammer, come back when you can afford one.") // TODO proper message
        }
    }

    private suspend fun Player.tradeIn() {
        npc<Neutral>("For that hammer I can offer you 1,000,000 coins for the trade-in. Do you accept?")
        choice {
            option<Neutral>("Yes, I'll take your offer.") {
                inventory.transaction {
                    remove("blast_fusion_hammer")
                    add("coins", HAMMER_PRICE)
                }
                if (inventory.transaction.error != TransactionError.None) {
                    return@option
                }
                AuditLog.event(this, "blast_fusion_hammer_sold", HAMMER_PRICE)
                item("blast_fusion_hammer", "You hand over the hammer and get 1,000,000 coins.") // TODO proper message
            }
            option<Neutral>("Sorry, I'll keep hold of the hammer for now.")
        }
    }

    companion object {
        private const val HAMMER_PRICE = 1_000_000
    }
}

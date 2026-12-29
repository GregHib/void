package content.quest.free.vampire_slayer

import content.entity.player.AdventurersLogs
import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import content.quest.questComplete
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.jingle
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Morgan : Script {
    init {
        npcOperate("Talk-to", "morgan") { talk() }

        npcOperate("Sell-rings", "morgan") {
            clayRings()
        }

        itemOnNPCOperate("*", "morgan") {
            when {
                it.item.id == "clay_ring_unfired" -> npc<Confused>("I can't buy that off you, you'll have to get it fired first.")
                it.item.id == "clay_ring" -> clayRings()
                it.item.id.contains("ring") -> npc<Sad>("I'm afraid only clay rings are of any use to me.")
                else -> noInterest()
            }
        }
    }

    private suspend fun Player.talk() {
        when (quest("vampire_slayer")) {
            "unstarted" -> {
                npc<Happy>("Praise Saradomin! He has brought you here to save us all!")
                player<Confused>("Wha-")
                npc<Pleased>("He has guided your steps to my door, so that I may beseech you to save my village from a terrible threat!")
                choice {
                    option<Quiz>("Why don't you save your own village?") {
                        // https://youtu.be/t7uFwMxEKLI?t=25
                        npc<Scared>("I, I, I couldn't. The fear grips me like a hand. I tremble at the idea of leaving my house!")
                        player<Quiz>("What is this terrible threat?")
                        ourVillage()
                    }
                    option<Quiz>("What terrible threat?") {
                        ourVillage()
                    }
                    anythingElse()
                }
            }
            "armed" -> {
                if (get("vampire_slayer_slain", false)) {
                    report()
                    return
                }
                // https://youtu.be/a7cswRncFAo?t=175
                npc<Quiz>("How can I help, brave adventurer?")
                player<Neutral>("I found out what equipment I need from Dr Harlow.")
                npc<Quiz>("Oh? And what has he told you to acquire?")
                val stake = inventory.contains("stake")
                val hammer = inventory.contains("stake_hammer")
                val garlic = inventory.contains("garlic")
                if (stake && hammer && garlic) {
                    // https://youtu.be/a7cswRncFAo?t=207
                    player<Happy>("I have everything I need to slay the vampire. I just wanted to let you know before I attempted it.")
                    npc<Scared>("Don't forget to prepare for the battle! If I have learned nothing else from Harlow, it is that vampires are fierce opponents.")
                    player<Neutral>("Yes, Dr Harlow emphasised that quite often.")
                    return
                }
                if (stake) {
                    player<Neutral>("I already have a stake, Harlow gave me a spare.")
                } else {
                    player<Neutral>("I'll still need to get a stake.") // TODO proper message
                }
                if (hammer) {
                    player<Neutral>("I have the special hammer made for striking stakes into vampires.")
                } else {
                    player<Neutral>("I'll still need to get a special hammer for striking stakes into vampires.") // TODO proper message
                }
                if (garlic) {
                    player<Neutral>("I have some garlic to weaken the vampire.") // TODO proper message
                } else {
                    player<Neutral>("I'll still need to get some garlic.")
                }
                npc<Shifty>("Harlow did tell me to always keep garlic on me. He insisted on constant vigilance against any possible threats.")
                npc<Quiz>("I used to have a large supply of it, but it's been disappearing. I think my wife dislikes the smell. Feel free to look around and see if you can find any she missed.")
                npc<Happy>("Can I help you with anything else?")
                choice {
                    option("I've spoken to Dr Harlow.")
                    anythingElse()
                    option("Never mind.")
                }
            }
            "completed" -> npc<Happy>("Thank you for saving our village from Count Draynor!")
            else -> npc<Neutral>("Speak to Dr Harlow at the Blue Moon Inn in Varrock. Tell him Morgan sent you.") // TODO proper message
        }
    }

    private suspend fun Player.ourVillage() {
        npc<Scared>("Our village is plagued by a vampire. He visits us frequently and demands blood payments or he will terrorise us all!")
        player<Confused>("This vampire showed up all of a sudden and started attacking your village?")
        npc<Sad>("I don't know, I just moved here with my wife. We'd move on again, but we're down on our luck and can't afford to.")
        npc<Neutral>("Besides, I don't want to abandon other innocents to this fate. This could be a good community, if only that vampire would leave us.")
        npc<Disheartened>("Will you help me, brave adventurer?")
        choice {
            option("Yes.") {
                player<Happy>("Yes, I'll help you.")
                npc<Happy>("Wonderful! You will succeed, I'm sure of it. You are very brave to take this on, but I think you should speak to my friend Harlow before you do anything else.")
                player<Quiz>("Who is this Harlow?")
                npc<Neutral>("He is a retired vampire slayer! I met him when I was on missionary, long ago. He will be able to advise you on the best methods to vanquish this vampire.")
                player<Angry>("You already know a vampire slayer? What do you need me for?")
                npc<Sad>("Harlow is...past his prime. He's seen too many evil things in his life and, to forget them, he drinks himself into oblivion. I fear he will slay vampires no more.")
                player<Quiz>("Where can I find this Harlow?")
                npc<Happy>("He spends his time at the Blue Moon inn, located in Varrock. If you enter Varrock from the south, it is the second building on your right. I'm sure it's filled with lively people, so you shouldn't miss it.")
                set("vampire_slayer", "started")
                player<Confused>("Okay, I'll go find Harlow.")
                npc<Happy>("May Saradomin protect you, my friend!")
            }
            option("No.") {
                npc<Neutral>("Please come back if you change your mind.") // TODO proper message
            }
        }
    }

    private fun ChoiceOption.anythingElse() {
        option<Neutral>("Anything else I can do for you?") {
            // https://www.youtube.com/watch?v=luz1XfszTrY
            npc<Neutral>("Actually you can, if you have some skill as a crafter. I heave one can have clay rings blessed to defend against foes; I could do with some of those. I'll buy as many as you can provide!")
            choice {
                option("I've brought clay rings for you.") {
                    clayRings()
                }
                option<Neutral>("Right. Well, see you.")
            }
        }
    }

    private suspend fun Player.clayRings() {
        player<Pleased>("I've brought clay rings for you.")
        when (val rings = inventory.count("clay_ring")) {
            0 -> npc<Quiz>("No, you haven't. Feel free to return with one, though.")
            1 -> buy()
            else -> {
                npc<Quiz>("May I buy all the rings you have with you?")
                choice {
                    option("Just one.") {
                        buy()
                    }
                    option("All.") {
                        inventory.transaction {
                            remove("clay_ring", rings)
                            add("coins", rings * 10)
                        }
                        item("coins_6", "Morgan trades your rings for a pile of coins, and stashes them safely away for later.")
                    }
                }
            }
        }
    }

    private suspend fun Player.buy() {
        inventory.transaction {
            remove("clay_ring")
            add("coins", 10)
        }
        item("coins_6", "Morgan trades your ring for a small pile of coins, and stashes it safely away for later.")
    }

    // https://runescape.wiki/w/Transcript:Vampyre_Slayer#Returning_to_Morgan
    private suspend fun Player.report() {
        player<Happy>("I've killed the vampire!")
        npc<Happy>("Praise Saradomin! Bless you! We are all saved, the vampire is slain!")
        complete()
    }

    // Reward: https://runescape.wiki/w/Vampyre_Slayer?oldid=3746973
    private fun Player.complete() {
        AuditLog.event(this, "quest_completed", "vampire_slayer")
        AdventurersLogs.questCompleted(this, "vampire_slayer", points = 3)
        set("vampire_slayer", "completed")
        clear("vampire_slayer_slain")
        inc("quest_points", 3)
        exp(Skill.Attack, 4825.0)
        refreshQuestJournal()
        // TODO proper message
        message("Congratulations, you've completed a quest: <col=081190>Vampire Slayer</col>.")
        jingle("quest_complete_1")
        questComplete("Vampire Slayer", "3 Quest Points", "4,825 Attack XP.", item = "stake")
    }
}

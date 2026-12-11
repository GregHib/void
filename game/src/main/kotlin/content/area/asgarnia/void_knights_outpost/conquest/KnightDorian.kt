package content.area.asgarnia.void_knights_outpost.conquest

import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Disheartened
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Laugh
import content.entity.player.dialogue.Pleased
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Scared
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.Shock
import content.entity.player.dialogue.type.ChoiceOption
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.conquest.ConquestFormation.Companion.openFormation
import content.minigame.conquest.ConquestRecruitment.Companion.defaultSquad
import content.minigame.conquest.ConquestRecruitment.Companion.openRecruitment
import content.minigame.conquest.ConquestRewards.Companion.openRewards
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class KnightDorian : Script {
    init {
        npcOperate("Talk-to", "knight_dorian_pest_control") {
            npc<Confused>("Hmm, if we were to deploy in this formation-")
            player<Scared>("Erm, excuse me?")
            npc<Shock>("Woah! Don't sneak up on me like that!")
            player<Laugh>("I was standing right here!")
            npc<Bored>("Yes, yes. Can I help you with something?")
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("What is this place?") {
                npc<Happy>("This is the Conquest training facility. Here we train recruits, such as yourself, to develop their commanding skills.")
                player<Confused>("What exactly is a Conquest?")
                npc<Happy>("A Conquest is the name we give to the training battles that are run here. During a Conquest, you will command various troops in an effort to eliminate your opponent's troops.")
                player<Quiz>("How does that help me, exactly?")
                npc<Happy>("You'll learn to command troops and formulate tactics: skills that might become invaluable in our continued struggle against the Void.")
                npc<Bored>("Of course, by taking part in a Conquest, you will also earn Commendations to trade in for rewards, as you see fit.")
                player<Shifty>("Interesting.")
                npc<Quiz>("Is there anything else I can help you with?")
                menu()
            }
            option<Quiz>("How do I recruit forces?") {
                npc<Happy>("There are two steps to recruiting your forces. First, you form a squad; second, you choose which Commands to take with you.")
                player<Confused>("How does that work?")
                npc<Happy>("I can help you with both steps. I'm the person to talk to if you want to select troops and Commands for a Conquest.")
                npc<Happy>("There are several different types of troop, each with their own strengths and weaknesses.")
                npc<Happy>("Bear in mind that powerful troops cost more. You must consider this when choosing the troops for your squad.")
                player<Confused>("Can you give me an example?")
                npc<Happy>("Well, you could recruit several smaller troops, such as Scouts, for the cost of a larger trooper, such as a Knight.")
                player<Quiz>("So, how much is this going to cost me, recruiting these troops?")
                npc<Bored>("Oh don't worry about your bank balance, you don't need to 'pay' anything. This is just a training exercise, recruit.")
                npc<Happy>("We have assigned the various troops an arbitary resource cost, just to simulate the expense of maintaining them in the field.")
                npc<Happy>("It's up to you to decide how you wish to balance your squad based on their cost.")
                player<Confused>("What about if some of my troops fall in battle...how do I go about replacing them?")
                npc<Laugh>("We're not about to go killing off our own forces! Remember, this is just a training exercise.")
                npc<Happy>("Troops defeated in combat will simply be removed from the Conquest and will be ready to fight again when you face a new opponent.")
                player<Confused>("Right, I think I understand.")
                npc<Happy>("Great! Did you want to take a look at the recruitment options now?")
                choice("Select an Option") {
                    option("Yes please.") {
                        openRecruitment()
                    }
                    noThanks()
                }
            }
            option<Quiz>("How do I deploy forces?") {
                npc<Happy>("I can help you to develop a formation, organising the positions of your troops in a Conquest.")
                player<Quiz>("How does that work?")
                npc<Happy>("Once you have recruited troops for your squad, you can come and see me to organise where - and in what formation - they are deployed on the battlefield.")
                npc<Quiz>("Would you like to try it now?")
                choice {
                    option("Yes please.") {
                        openFormation()
                    }
                    noThanks()
                }
            }
            option<Quiz>("Could you set me up with the default squad?") {
                npc<Pleased>("Very well, just let me make the arrangements here...")
                defaultSquad()
                npc<Happy>("There we are, you should be all set to go now.")
                player<Happy>("Thanks!")
                npc<Quiz>("Can I help you with anything else?")
                menu()
            }
            option<Happy>("I'd like to spend some of my Commendations.") {
                npc<Happy>("Certainly.")
                openRewards()
            }
        }
    }

    private fun ChoiceOption.noThanks() {
        option<Bored>("No thanks.") {
            npc<Disheartened>("Very well. Was there anything else I could help you with?")
            menu()
        }
    }
}

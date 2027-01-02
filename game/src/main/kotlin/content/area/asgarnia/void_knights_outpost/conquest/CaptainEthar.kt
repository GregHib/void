package content.area.asgarnia.void_knights_outpost.conquest

import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Disheartened
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.minigame.conquest.ConquestTutorial.Companion.startConquestTutorial
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel

class CaptainEthar : Script {
    init {
        npcOperate("Talk-to", "captain_ethar_pest_control") {
            npc<Happy>("Greetings, recruit! Have you come for some Conquest training?")
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option<Quiz>("What is this place?") {
                npc<Happy>("This is the Conquest training facility. Here we train recruits, such as yourself, to develop their commanding skills.")
                player<Confused>("What exactly is a Conquest?")
                npc<Happy>("A Conquest is the name we give to the training battles that are run here. During a Conquest, you will command various troops in an effort to eliminate your opponent's troops.")
            }
            option<Quiz>("Could you give me a tutorial?") {
                if (combatLevel < 40) {
                    npc<Confused>("I'm sorry, recruit, but you'll need more experience of battle before you can take part in our Conquest training exercise.")
                    player<Sad>("Oh, alright then.")
                    npc<Quiz>("Was there anything else I can help you with?")
                    menu()
                } else {
                    npc<Happy>("Certainly. I can give you a quick tutorial now, if you wish?")
                    choice("Select an Option") {
                        option("Yes please.") {
                            player<Happy>("Yes please.")
                            npc<Happy>("Very well, let us begin.")
                            startConquestTutorial()
                        }
                        option("No thanks.") {
                            player<Bored>("No thanks.")
                            npc<Disheartened>("Very well. Is there something else I can help you with?")
                        }
                    }
                }
            }
            option<Quiz>("How do I start a Conquest?") {
                npc<Happy>("Head down the stairs to my right. You'll find two waiting chambers there.")
                npc<Happy>("In the southern waiting chamber you'll be able to issue challenges to potential opponents.")
                npc<Happy>("If they accept your challenge, you can agree on terms for the Conquest before you get started.")
                player<Confused>("What about the other waiting chamber?")
                npc<Happy>("If you enter the northern waiting chamber, we'll automatically pair you with a suitably skilled opponent.")
                player<Happy>("That doesn't seem too complicated.")
                npc<Shifty>("Don't forget to speak with Knight Dorian to customise your forces first.")
                player<Quiz>("Customise my forces?")
                npc<Confused>("It's probably best if you speak with Knight Dorian to learn more about customising your forces.")
            }
            option<Happy>("I'd like to spend some of my Commendations.") {
                npc<Happy>("Certainly.")
                open("conquest_rewards")
            }
        }
    }
}

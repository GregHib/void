package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill

class Ajjat : Script {

    init {
        npcOperate("Talk-to", "ajjat") {
            npc<Neutral>("Greetings, fellow warrior. I am Ajjat, former Black Knight and now training officer here in the Warriors' Guild.")
            menu()
        }
    }

    private suspend fun Player.menu() {
        val mastered = skillcapeMastered(Skill.Attack)
        if (mastered) {
            npc<Neutral>("Ah, but I can see you are already a master in the fine art of attacking, perhaps you have come to me to purchase a Skillcape of Attack, and thus join the elite few who have mastered this exacting skill?")
        }
        choice {
            if (mastered) {
                option("May I buy a Skillcape of Attack, please?") {
                    skillcape()
                }
            } else {
                // Guess: borrowed from the other skill masters
                option<Quiz>("Please tell me more about skillcapes.") {
                    npc<Neutral>("Of course. Skillcapes are a symbol of achievement. Only people who have mastered a skill and reached level 99 can get their hands on them and gain the benefits they carry.")
                    menu()
                }
            }
            option<Quiz>("Black Knight? Why are you here?") {
                npc<Neutral>("Indeed I was, however, their...methods did not match with my ideals, so I left. Harrallak, recognising my talent as a warrior, took me in and offered me a job here.")
                player<Neutral>("Hmm...well, if Harrallak trusts you, I guess I can.")
                menu()
            }
            option("What's the dummy room all about?") {
                player<Quiz>("What's the Dummy Room all about?")
                npc<Happy>("Ahh yes, the dummies. Another ingenious invention of the noble dwarf, Gamfred. They're mechanical, you see, and pop up out of the floor. You have to hit them with the correct attack mode before they disappear again.")
                player<Quiz>("So, how do I tell which one is which?")
                npc<Happy>("There are two different ways. One indication is their colour, the other is the pose and weapons they are holding, for instance, the one holding daggers you will need to hit with a piercing attack.")
                npc<Happy>("In the room, you will find a poster on the wall to help you recognise each different dummy.")
                player<Happy>("That sounds ingenious!")
                npc<Happy>("Indeed, you may find that you need several weapons to be successful all of the time, but keep trying. The weapons shop upstairs may help you there.")
                menu()
            }
        }
    }

    private suspend fun Player.skillcape() {
        npc<Neutral>("Most certainly; unfortunately being such a prestigious item, they are appropriately expensive. I'm afraid I must ask you for 99,000 gold.")
        choice("Choose an option:") {
            option("99,000 coins? That's much too expensive.") {
                player<Neutral>("I know where to find you if I change my mind.")
            }
            option<Happy>("I think I have the money right here, actually.") {
                buySkillcape(Skill.Attack)
            }
        }
    }
}

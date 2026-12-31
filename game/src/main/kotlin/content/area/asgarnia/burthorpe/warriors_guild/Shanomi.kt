package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.name

class Shanomi : Script {

    // Said one after the other rather than at random
    private val overheads = listOf(
        "Think not dishonestly.",
        "The Way in training is.",
        "Acquainted with every art become.",
        "Ways of all professions know you.",
        "Gain and loss between you must distinguish.",
        "Judgement and understanding for everything develop you must.",
        "Those things which cannot be seen, perceive them.",
        "Trifles pay attention even to.",
        "Do nothing which is of no use.",
        "Way of the Warrior this is.",
    )

    init {
        npcSpawn("shanomi") {
            softTimers.start("shanomi_overhead")
        }

        npcTimerStart("shanomi_overhead") { 15 }

        npcTimerTick("shanomi_overhead") {
            val line = get("shanomi_line", 0)
            say(overheads[line])
            set("shanomi_line", (line + 1) % overheads.size)
            if (line == overheads.lastIndex) 100 else 15
        }

        npcOperate("Talk-to", "shanomi") { (target) ->
            npc<Neutral>("Hail warrior! Shanomi I am. Proud keeper of these wonderful magical machines. Who you are?")
            player<Neutral>("I am $name.")
            menu(target)
        }
    }

    private suspend fun Player.menu(shanomi: NPC) {
        choice {
            option<Quiz>("What do I do here?") {
                npc<Happy>("A spare suit of plate armour need you will. Full helm, plate leggings and platebody yes? Placing it in the centre of the magical machines you will be doing. KA-POOF! The armour, it attacks most furiously as if alive! Kill it you must, yes.")
                player<Quiz>("So I use a full set of plate armour on the centre plate of the machines and it will animate it? Then I have to kill my own armour... how bizarre!")
                npc<Happy>("Yes. It is as you are saying. For this earn tokens you will. Also gain experience in combat you will. Trained long and hard here have I.")
                player<Quiz>("You're not from around here are you...?")
                npc<Happy>("It is as you say.")
                player<Quiz>("So will I lose my armour?")
                npc<Neutral>("Lose armour you will if damaged too much it becomes. Rare this is, but still possible. If kill you the armour does, also lose armour you will.")
                player<Quiz>("So, occasionally I might lose a bit because it's being bashed about and I'll obviously lose it if I die... that it?")
                npc<Happy>("It is as you say.")
                menu(shanomi)
            }
            option<Quiz>("Where do the machines come from?") {
                npc<Neutral>("Make them I did, with magics.")
                player<Quiz>("Magic, in the Warrior's Guild?")
                npc<Neutral>("A skilled warrior also am I. Harrallak mistakes does not make. Potential in my invention he sees and opportunity grasps.")
                player<Happy>("I see, so you made the magical machines and Harrallak saw how they could be used in the guild to train warrior's combat... interesting. Harrallak certainly is an intelligent guy.")
                npc<Happy>("It is as you say.")
                menu(shanomi)
            }
            option<Happy>("Bye.") {
                npc<Neutral>("Health be with you travelling.")
                shanomi.anim("emote_bow")
            }
        }
    }
}

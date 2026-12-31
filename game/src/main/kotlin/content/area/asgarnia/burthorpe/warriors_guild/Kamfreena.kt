package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

class Kamfreena : Script {

    private val overheads = listOf(
        "He who speaks in anger makes his anger heard, but his words forgotten.",
        "Life isn't fair, that doesn't mean you can't win.",
        "When you aim for perfection, you discover it's a moving target.",
    )

    init {
        npcSpawn("kamfreena") {
            softTimers.start("kamfreena_overhead")
        }

        npcTimerStart("kamfreena_overhead") { 50 }

        npcTimerTick("kamfreena_overhead") {
            say(overheads.random(random))
            Timer.CONTINUE
        }

        npcOperate("Talk-to", "kamfreena") {
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option("Talk about Kamfreena.") {
                npc<Happy>("Why hello there! I'm Kamfreena. Like the look of my pets? I think they're eyeing you up.")
                player<Bored>("That was a really bad pun.")
                npc<Sad>("Sorry... I don't get to see the rest of the guild much, stuck up here. The Cyclopes don't talk much you see.")
                player<Quiz>("Shouldn't that be cyclopses?")
                npc<Laugh>("Nope! Cyclopes is the plural of cyclops. One cyclops, many cyclopes.")
                player<Happy>("Oh, right, thanks.")
                menu()
            }
            option("Talk about the cyclopses.") {
                cyclopes()
            }
        }
    }

    private suspend fun Player.cyclopes() {
        choice {
            option<Quiz>("Where are they from?") {
                npc<Happy>("They're from the far-eastern lands. Indeed, the slayer masters have been in contact with us and are very interested in them. Vannaka and Chaeldar were especially interested.")
                cyclopes()
            }
            option<Quiz>("How did they get here?") {
                npc<Happy>("Ahh.. our guildmaster, Harrallak, went on an expedition there. He brought them back with him.")
                cyclopes()
            }
            option<Quiz>("Why are they here?") {
                npc<Happy>("For the warriors to train on of course! They also drop a rather nice blade.")
                player<Quiz>("Oh? What would that be?")
                npc<Shifty>("Defenders.")
                player<Confused>("Err what are they?")
                npc<Happy>("It's a blade you can defend with using your shield hand, like I have.")
                player<Shock>("Wow!")
                // RS3 says "For every 50 tokens you collect around the guild, you can spend one minute with my pets.", changed to match what's charged
                npc<Happy>("For every 20 tokens of one type you collect around the guild, or 3 of every type, you can spend one minute with my pets. As you obtain defenders, you can show them to me and obtain even better ones, but remember: if you lose them, you'll have to start at bronze all over again. I'd advise keeping a spare in the bank.")
                player<Happy>("Okay!")
                npc<Happy>("Oh, by the way, you'll need to earn 200 tokens of one type or 30 tokens of each type before I'll let you in!")
                player<Happy>("Right, I'd better go play some games then!")
                cyclopes()
            }
            option<Happy>("Bye!") {
                npc<Happy>("See you back here soon I hope!")
            }
        }
    }
}

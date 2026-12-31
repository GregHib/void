package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class Jimmy : Script {

    init {
        npcOperate("Talk-to", "jimmy") {
            npc<Drunk>("'Ello there.")
            menu()
        }
    }

    private suspend fun Player.menu() {
        choice {
            option("Tell me about this room.") {
                player<Quiz>("Tell me about this room?")
                npc<Drunk>("Well... s'like thish...")
                npc<Drunk>("Thish here'sh a shtore room right?")
                player<Happy>("A store room you mean?")
                npc<Drunk>("That'sh what I shaid! *HIC* A shtore room.... Now technic'ly shpeaking, I should be outshide guarding it...")
                player<Happy>("But you just nipped in to have a quick drink?")
                npc<Drunk>("Yep... and to practish.")
                player<Happy>("Practish? I mean.. practise what?")
                npc<Drunk>("Keg balancin. I'm the besht.")
                menu()
            }
            option("Tell me how to balance kegs.") {
                player<Quiz>("Tell me how to balance kegs?")
                npc<Drunk>("Yer very very shtrange. But.... you pick the keg up, and balance it on yer head, then you pick another keg up and put that on top. S'really very eashy.")
                player<Happy>("Eashy?")
                npc<Drunk>("Yesh. Eashy.")
                npc<Drunk>("But you couldn't ever balansh ash many ash meee!")
                player<Shock>("That sounds like a challenge, I'll show you!")
                menu()
            }
            option<Quiz>("What's with the multicoloured furniture?") {
                npc<Drunk>("Keg tag. S'my invenshun.")
                player<Happy>("Keg tag? How does that work?")
                npc<Drunk>("Eashy. Balance kegsh on yer head, then shee if you can tag the coloured shtuff in order, before you loshe control of yer kegsh.")
                player<Quiz>("So, I put some kegs on my head, then go around tagging each of the coloured furniture in order. Sounds easy! What do I get?")
                npc<Drunk>("Well...I could teash yer shumfin' abou' strength.")
                player<Happy>("Knowledge in strength. Hmm, could be useful.")
                menu()
            }
            option<Happy>("Bye!") {
                npc<Drunk>("Shure you wouldn't like an ickle drinkie fore yer go?")
                player<Neutral>("No thanks, got things to do, people to see, tokens to earn...")
            }
        }
    }
}

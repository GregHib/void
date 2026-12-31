package content.area.asgarnia.burthorpe.warriors_guild

import content.entity.player.dialogue.*
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.male

class ShotPutReferee : Script {

    init {
        npcOperate("Talk-to", "ref") {
            val title = if (male) "Sir" else "Madam"
            npc<Neutral>("Greetings, $title.")
            choice {
                option<Quiz>("Tell me about the shotput area.") {
                    area(title)
                }
                option<Quiz>("Do you have any tips for me?") {
                    tips(title)
                }
                option<Happy>("Bye!") {
                    npc<Happy>("Good luck $title.")
                }
            }
        }
    }

    private suspend fun Player.area(title: String) {
        npc<Happy>("Of course $title. There are two different weights of shot...")
        player<Quiz>("Shot?")
        npc<Neutral>("Yes $title. Shot. The iron spheres that are propelled by the chemical energy stored in your body.")
        player<Quiz>("The... what?")
        npc<Neutral>("Your strength $title. The stronger you are, the further you can throw the shot, but there are other factors of course, like your technique.")
        player<Quiz>("What's that then?")
        npc<Neutral>("The style of the shot $title.")
        player<Shock>("Iron has style??")
        statement("The referee sighs, rolls his eyes and continues....")
        npc<Neutral>("$title, the style in which you throw the shot, not the style of the iron.")
        player<Happy>("Oh! You mean the spinny round thing or the chuck it straight?")
        npc<Neutral>("Crudely put, $title, but yes. Some are more difficult than others. Experiment and see which you prefer.")
        player<Happy>("Thanks for the help!")
        npc<Neutral>("You are welcome, $title.")
    }

    private suspend fun Player.tips(title: String) {
        npc<Quiz>("Tips, $title?")
        player<Happy>("Yes, like how can I do better than everyone else.")
        npc<Neutral>("$title may find that a fine powder applied to the hands may give one an advantage when putting the shot.")
        player<Happy>("You mean if I grind something up and put dust on my hands I'll chuck the ball further?")
        npc<Neutral>("Yes, $title.")
        player<Happy>("Thanks!")
        npc<Neutral>("You are welcome, $title.")
    }
}

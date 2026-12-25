package content.area.kandarin.seers_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class Galahad : Script {

    init {
        npcOperate("Talk-to", "galahad") {
            npc<Happy>("Welcome to my home. It's rare for me to have guests! Would you like a cup of tea? I'll just put the kettle on.")
            statement("Brother Galahad hangs a kettle over the fire.")
            choice {
                option<Quiz>("Are you any relation to Sir Galahad?") {
                    npc<Neutral>("I AM Sir Galahad.")
                    npc<Neutral>("Although I've retired as a Knight, and now live as a solitary monk. Also, I prefer to be known as brother rather than sir now. Half a moment, your cup of tea is ready.")
                    cupOfTea()
                }
                option<Quiz>("Do you get lonely here on your own?") {
                    npc<Sad>("Sometimes I do, yes. Still not many people to share my solidarity with, as most of the religious men around here are worshippers of Saradomin. Half a moment, your cup of tea is ready.")
                    cupOfTea()
                }
            }
        }
    }

    private suspend fun Player.cupOfTea() {
        addOrDrop("cup_of_tea")
        set("stir_galahad_task", true)
        item("cup_of_tea", "Brother Galahad gives you a cup of tea.") // TODO proper message
    }
}

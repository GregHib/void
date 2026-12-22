package content.area.kandarin.tree_gnome_village

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import content.quest.questStarted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player

class Elkoy : Script {

    init {
        npcOperate("Talk-to", "elkoy_tree_gnome_village*") { (target) ->
            val outside = target.id == "elkoy_tree_gnome_village" || target.id == "elkoy_tree_gnome_village_3"
            if (!questCompleted("tree_gnome_village")) {
                player<Neutral>("Hello there.")
                npc<Happy>(if (outside) "Hello, welcome to our maze. I'm Elkoy the tree gnome." else "Hello, welcome to our village. I'm Elkoy the tree gnome.")
                player<Quiz>(if (outside) "I haven't heard of your sort." else "I haven't heard of your sort before.")
                npc<Sad>("There's not many of us left. Once you could find tree gnomes anywhere in the world, now we hide in small groups to avoid capture.")
                player<Quiz>("Capture by whom?")
                npc<Angry>("Tree gnomes have been hunted for so called 'fun' since as long as I can remember.")
                npc<Sad>("Our main threat nowadays are General Khazard's troops. They know no mercy, but are also very dense. They'll never find their way through our maze.")
                npc<Neutral>("Have fun.")
            } else {
                player<Happy>("Hello Elkoy.")
                npc<Happy>(if (outside) "Hi there, I hope life is treating you well. Would you like me to show you the way to the village?" else "Hi there, I hope life is treating you well. Would you like me to show you the way out of the village?")
                choice {
                    option<Happy>("Yes please.") {
                        guide(outside)
                    }
                    if (outside) {
                        option<Neutral>("No thanks Elkoy.") {
                            npc<Neutral>("Ok then, take care.")
                        }
                    } else {
                        option<Neutral>("Not now, thanks.")
                    }
                }
            }
        }

        npcOperate("Follow", "elkoy_tree_gnome_village*") { (target) ->
            if (!questStarted("tree_gnome_village")) {
                return@npcOperate
            }
            guide(target.id == "elkoy_tree_gnome_village" || target.id == "elkoy_tree_gnome_village_3")
        }
    }

    private suspend fun Player.guide(outside: Boolean) {
        message("Elkoy guides you through the maze.")
        if (outside) {
            tele(2515, 3160)
            npc<Sad>("Here we are. Feel free to have a look around.")
        } else {
            tele(2504, 3190)
            npc<Sad>("Here we are. Have a safe journey.")
        }
    }
}

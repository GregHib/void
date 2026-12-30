package content.area.kandarin.seers_village

import content.achievement.tasks
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.inv.item.addOrDrop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player

class Stankers : Script {

    init {
        npcOperate("Talk-to", "stankers") {
            player<Neutral>("Hello.")
            choice {
                option<Quiz>("Are these your trucks?") {
                    npc<Happy>("Yes, I use them to transport coal over the river. I will let other people use them too, I'm a nice person like that...")
                    npc<Neutral>("Just put coal in a truck and I'll move it down to my depot over the river.")
                }
                option<Happy>("Hello Mr. Stankers.") {
                    npc<Quiz>("Would you like a poison chalice?")
                    choice {
                        option<Happy>("Yes please.") {
                            poisonChalice()
                        }
                        option<Quiz>("What's a poison chalice?") {
                            npc<Neutral>("It's an exciting drink I've invented. I don't know what it tastes like, I haven't tried it myself.")
                            choice {
                                option<Happy>("Yes please.") {
                                    poisonChalice()
                                }
                                option<Neutral>("No thank you.")
                            }
                        }
                        option<Neutral>("No thank you.")
                    }
                }
                tasks("seers_village_medium")
            }
        }
    }

    private fun Player.poisonChalice() {
        addOrDrop("poison_chalice")
        message("Stankers hands you a glass of strangely coloured liquid...")
    }
}

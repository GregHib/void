package content.minigame.skullball

import content.area.morytania.haunted_woods.WerewolfGuard
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script

/**
 * https://runescape.wiki/w/Transcript:Skullball_Trainer
 */
class SkullballTrainer : Script {

    init {
        npcOperate("Talk-To", "skullball_trainer") {
            if (!WerewolfGuard.disguised(this)) {
                npc("dog_no", "Grrr - you don't belong in here, human!")
                return@npcOperate
            }
            player<Quiz>("What is this place?")
            npc("dog_normal", "This is the Skullball Course.")
            npc("dog_normal", "Go and talk to the boss at the beginning of the course if you'd like a go.")
        }
    }
}

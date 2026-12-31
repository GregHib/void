package content.area.troll_country.death_plateau

import content.activity.treasure_trails.ClueScroll
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script

/**
 * https://oldschool.runescape.wiki/w/Transcript:Saba
 */
class Saba : Script {

    init {
        npcOperate("Talk-to", "saba") { (target) ->
            if (ClueScroll.challenge(this, target)) {
                return@npcOperate
            }
            if (!questCompleted("death_plateau")) {
                player<Neutral>("Hello!")
                npc<Angry>("Why won't people leave me alone?!")
                return@npcOperate
            }
            player<Neutral>("Hello.")
            npc<Quiz>("Have you got rid of those pesky trolls yet?")
            player<Happy>("They will be gone soon! The Imperial Guard will use a secret way that starts from the back of the Sherpa's hut to destroy the troll camp!")
            npc<Neutral>("I shall have peace again at last!")
            npc<Angry>("If those pesky humans don't start trampling all over Death Plateau again that is!")
        }
    }
}

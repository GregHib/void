package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script

class Kalron : Script {

    init {
        npcOperate("Talk-to", "kalron_tree_gnome_village") {
            // TODO only the unstarted dialogue was seen in recordings
            when (quest("tree_gnome_village")) {
                "unstarted" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Gotta find a way out. We built this maze for protection but I can't get used to it. I'm always getting lost.")
                }
                "hunt_warlord", "warlord_defeated" -> {
                    player<Neutral>("Hello there.")
                    npc<Neutral>("Oh my, oh my, the village has been pillaged and I'm still lost. Oh dear.")
                }
                "orbs_recovered" -> {
                    player<Neutral>("Hello little man.")
                    npc<Neutral>("Hello. I hope they come out and find me soon. It's getting cold.")
                }
                "completed" -> {
                    player<Neutral>("Hello there, you look lost.")
                    npc<Neutral>("Are you trying to be funny?")
                    player<Neutral>("No.")
                    npc<Neutral>("Hmmm.")
                }
                else -> {
                    player<Neutral>("Hello, how are you?")
                    npc<Neutral>("Oh my. I'll never find my way back before Khazard's men come and hunt me down.")
                }
            }
        }
    }
}

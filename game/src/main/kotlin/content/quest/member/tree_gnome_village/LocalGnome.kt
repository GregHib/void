package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import world.gregs.voidps.engine.Script

class LocalGnome : Script {

    init {
        npcOperate("Talk-to", "local_gnome_tree_gnome_village") {
            // TODO only the singing was seen in recordings
            when (quest("tree_gnome_village")) {
                "orb_recovered" -> {
                    player<Neutral>("Hello little man.")
                    npc<Neutral>("Little man stronger than big man. Hee hee, lardi dee, lardi da.")
                }
                "hunt_warlord", "warlord_defeated" -> {
                    player<Neutral>("Hi.")
                    npc<Neutral>("Must save the orbs and kill the Khazard warlord. That will be fun, hee hee.")
                }
                "orbs_recovered" -> {
                    player<Neutral>("Hello gnome.")
                    npc<Neutral>("Soon we're gonna have the sacred ceremony and boy am I going to party. Lock up your daughters. Hee hee.")
                }
                "completed" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("You're the best!")
                    player<Neutral>("Thanks.")
                    npc<Neutral>("Well I'm better. Hee hee.")
                }
                else -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Lardi dee, lardi da.")
                    player<Neutral>("Are you alright?")
                    statement("The gnome appears to be singing.")
                }
            }
        }
    }
}

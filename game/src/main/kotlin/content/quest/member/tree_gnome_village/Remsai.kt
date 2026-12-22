package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.quest
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.inventory

class Remsai : Script {

    init {
        npcOperate("Talk-to", "remsai_tree_gnome_village") {
            when (quest("tree_gnome_village")) {
                "unstarted" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Well done, well done. Not many find their way in here.")
                    npc<Neutral>("I'm Remsai, a tree gnome. We live in this maze for our protection. Have a look around and enjoy.")
                }
                "orb_recovered" -> {
                    // TODO not seen in recordings
                    player<Neutral>("Hello Remsai.")
                    npc<Neutral>("Hello, did you find the orb?")
                    if (inventory.contains("orb_of_protection")) {
                        player<Neutral>("I have it here.")
                        npc<Neutral>("You're our saviour.")
                    } else {
                        player<Neutral>("No, I'm afraid not.")
                        npc<Neutral>("Please, we must have the orb if we are to survive.")
                    }
                }
                "hunt_warlord" -> {
                    player<Neutral>("Are you ok?")
                    npc<Neutral>("Khazard's men came. Without the orb we were defenceless. They killed many and then took our last hope, the other orbs.")
                    npc<Neutral>("Now surely we're all doomed. Without them the spirit tree is useless.")
                }
                "warlord_defeated", "orbs_recovered" -> {
                    player<Neutral>("I've returned.")
                    npc<Neutral>("You're back, well done brave adventurer. Now the orbs are safe we can perform the ritual for the spirit tree. We can live in peace once again.")
                }
                "completed" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("Hi there traveller. You're a legend around these parts.")
                    player<Neutral>("Thanks Remsai.")
                }
                else -> {
                    npc<Neutral>("Oh my, oh my!")
                    player<Neutral>("What's wrong?")
                    npc<Neutral>("The orb, they have the orb. It must be returned or we're doomed.")
                }
            }
        }
    }
}

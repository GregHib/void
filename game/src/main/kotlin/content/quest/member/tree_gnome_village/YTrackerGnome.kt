package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.Shifty
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class YTrackerGnome : Script {

    init {
        // Talked to through the bars of his cell
        npcApproach("Talk-to", "tracker_gnome_2_battlefield") {
            approachRange(2, update = false)
            when (quest("tree_gnome_village")) {
                "unstarted" -> {
                    player<Neutral>("Hello.")
                    npc<Neutral>("I can't talk now. If the guards catch me I'll be dead gnome meat.")
                }
                "logs_delivered", "coordinates_obtained" -> if (get("tree_gnome_village_briefed", false)) coordinate() else battle()
                "stronghold_open" -> {
                    player<Neutral>("Hello again.")
                    npc<Neutral>("Well done, you've broken down their defences. This battle must be ours.")
                }
                "orb_recovered" -> {
                    // TODO not seen in recordings
                    player<Neutral>("How are you tracker?")
                    npc<Neutral>("Now we have the orb I'm much better. Soon my comrades will come and free me.")
                }
                "hunt_warlord", "warlord_defeated", "orbs_recovered", "completed" -> {
                    player<Neutral>("Hello.")
                    npc<Bored>("When will this battle end? I feel like I've been locked up my whole life.")
                }
                else -> battle()
            }
        }
    }

    private suspend fun Player.battle() {
        player<Neutral>("Hi there.")
        npc<Neutral>("The battle is far from over. If you have a pure heart you will help us win.")
    }

    private suspend fun Player.coordinate() {
        player<Quiz>("Are you OK?")
        npc<Bored>("They caught me spying on the stronghold. They beat and tortured me.")
        npc<Angry>("But I didn't crack. I told them nothing. They can't break me!")
        player<Sad>("I'm sorry.")
        npc<Shifty>("Don't be. I have the position of the stronghold!")
        statement("The gnome tells you the <col=003366>y</col> coordinate.")
        set("tree_gnome_village_trackers", get("tree_gnome_village_trackers", 0) or 2)
        refreshQuestJournal()
        player<Happy>("Well done.")
        npc<Shifty>("Now leave before they find you and all is lost.")
        player<Neutral>("Hang in there.")
        npc<Angry>("Go!")
    }
}

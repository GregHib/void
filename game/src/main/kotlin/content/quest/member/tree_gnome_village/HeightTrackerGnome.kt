package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Bored
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class HeightTrackerGnome : Script {

    init {
        npcOperate("Talk-to", "tracker_gnome_1_battlefield") {
            when (quest("tree_gnome_village")) {
                "logs_delivered", "coordinates_obtained" -> if (get("tree_gnome_village_briefed", false)) coordinate() else busy()
                "stronghold_open" -> {
                    player<Neutral>("Hello again.")
                    npc<Neutral>("Well done, you've broken down their defences. This battle must be ours.")
                }
                "orb_recovered" -> {
                    // TODO not seen in recordings
                    player<Neutral>("How are you tracker?")
                    npc<Neutral>("Now we have the orb I'm much better. They won't stand a chance without it.")
                }
                "hunt_warlord", "warlord_defeated", "orbs_recovered", "completed" -> {
                    player<Neutral>("Hello.")
                    npc<Bored>("When will this battle end? I feel like I've been fighting forever.")
                }
                else -> busy()
            }
        }
    }

    private suspend fun Player.busy() {
        player<Neutral>("Hello.")
        npc<Angry>("I can't talk now. Can't you see we're trying to win a battle here?")
    }

    private suspend fun Player.coordinate() {
        player<Quiz>("Do you know the coordinates of the Khazard stronghold?")
        npc<Happy>("I managed to get one, although it wasn't easy.")
        statement("The gnome tells you the height coordinate.")
        set("tree_gnome_village_trackers", get("tree_gnome_village_trackers", 0) or 1)
        refreshQuestJournal()
        player<Happy>("Well done.")
        npc<Neutral>("The other two tracker gnomes should have the other coordinates if they're still alive.")
        player<Neutral>("OK, take care.")
    }
}

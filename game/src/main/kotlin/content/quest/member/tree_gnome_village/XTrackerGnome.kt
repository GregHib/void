package content.quest.member.tree_gnome_village

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Confused
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.entity.player.dialogue.type.statement
import content.quest.quest
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class XTrackerGnome : Script {

    init {
        npcOperate("Talk-to", "tracker_gnome_3_battlefield") {
            when (quest("tree_gnome_village")) {
                "unstarted" -> {
                    player<Neutral>("Hello.")
                    npc<Angry>("I can't talk now. Can't you see we're trying to win a battle here?")
                }
                "logs_delivered", "coordinates_obtained" -> if (get("tree_gnome_village_briefed", false)) coordinate() else war()
                "stronghold_open", "orb_recovered" -> {
                    player<Neutral>("Hello again.")
                    npc<Confused>("Don't talk to me, you can't see me. No one can, just the demons.")
                }
                "hunt_warlord", "warlord_defeated", "orbs_recovered", "completed" -> {
                    player<Neutral>("Hello.")
                    npc<Confused>("I feel dizzy, where am I? I need some rest.")
                    player<Confused>("I think you do.")
                }
                else -> war()
            }
        }
    }

    private suspend fun Player.war() {
        // TODO not seen in recordings
        player<Neutral>("Hi there.")
        npc<Neutral>("I can't stand this war. The misery, the pain, it's driving me crazy! When will it end?")
    }

    private suspend fun Player.coordinate() {
        player<Quiz>("Are you OK?")
        npc<Confused>("OK? Who's OK? Not me! Hee hee!")
        player<Quiz>("What's wrong?")
        npc<Confused>("You can't see me, no one can. Monsters, demons, they're all around me!")
        player<Quiz>("What do you mean? Do you have the coordinate for the Khazard stronghold?")
        npc<Confused>("Who holds the stronghold?")
        player<Confused>("What?")
        val clue = when (get("tree_gnome_village_coordinate", 1)) {
            1 -> "Less than my hands."
            2 -> "More than my head, less than my fingers." // TODO not seen in recordings
            3 -> "More than we, less than our feet."
            else -> "My legs and your legs, ha ha ha!"
        }
        npc<Confused>(clue)
        set("tree_gnome_village_trackers", get("tree_gnome_village_trackers", 0) or 4)
        refreshQuestJournal()
        player<Confused>("You're mad.")
        npc<Confused>("Dance with me, and Khazard's men are beat.")
        statement("The toll of war has affected his mind.")
        player<Sad>("I'll pray for you.")
        npc<Confused>("All day we pray in the hay, hee hee.")
    }
}

package content.quest.member.tree_gnome_village

import content.quest.quest
import content.quest.questJournal
import content.quest.questStage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class TreeGnomeVillageJournal : Script {

    init {
        questJournalOpen("tree_gnome_village") {
            questJournal("Tree Gnome Village", lines())
        }
    }

    private fun Player.lines(): List<String> {
        if (quest("tree_gnome_village") == "unstarted") {
            return listOf(
                "<navy>I can start this quest by speaking to <maroon>Bolren<navy> at the center of the",
                "<navy><maroon>Tree Gnome maze<navy>, West of <maroon>Port Khazard<navy>.",
            )
        }
        val stage = questStage("tree_gnome_village")
        val lines = mutableListOf(
            "<str>I spoke to King Bolren who told me that one of their orbs of",
            "<str>protection has been stolen by Khazard troops.",
            "",
        )
        if (stage == questStage("tree_gnome_village", "started") && !get("tree_gnome_village_montai_met", false)) {
            lines.add("<maroon>Commander Montai<navy>, <maroon>North<navy> of the maze, can help me get it")
            return lines
        }
        lines.add("<str>I spoke to Montai. The orb was in the Khazard stronghold North of")
        lines.add("<str>the battlefield, but it was secure in there.")
        lines.add("")
        if (stage == questStage("tree_gnome_village", "started")) {
            lines.add("<navy>I need to bring Montai <maroon>logs<navy> to fortify their defences")
            return lines
        }
        lines.add("<str>I brought Montai logs to help fortify their defences.")
        if (stage == questStage("tree_gnome_village", "logs_delivered") && !get("tree_gnome_village_briefed", false)) {
            lines.add("<navy>I should speak to <maroon>Montai<navy> again and see what to do next")
            return lines
        }
        lines.add("<str>Now their defences were secure, they were ready to use the")
        lines.add("<str>Gnome Ballista to break through the enemy defences.")
        lines.add("")
        if (stage <= questStage("tree_gnome_village", "coordinates_obtained")) {
            trackerLines(lines)
            return lines
        }
        lines.add("<str>I found the three trackers and used their coordinates to fire the")
        lines.add("<str>ballista straight into the Khazard stronghold.")
        if (stage == questStage("tree_gnome_village", "stronghold_open")) {
            lines.add("<navy>With the <maroon>Khazard stronghold<navy> exposed I should get inside and")
            lines.add("<navy>retrieve the gnomes' <maroon>orb of protection")
            return lines
        }
        lines.add("<str>With the stronghold breached by ballista fire, I was able to make")
        lines.add("<str>my way inside and recover the orb of protection.")
        lines.add("")
        if (stage == questStage("tree_gnome_village", "orb_recovered")) {
            lines.add("<navy>I should return the <maroon>orb<navy> to <maroon>King Bolren<navy> immediately")
            return lines
        }
        lines.add("<str>I returned the orb to King Bolren, but while I was busy getting it")
        lines.add("<str>the Khazard troops invaded the village and stole the remaining two")
        lines.add("<str>orbs before heading north.")
        lines.add("")
        if (stage == questStage("tree_gnome_village", "hunt_warlord")) {
            lines.add("<navy>I should retrieve the two remaining <maroon>orbs<navy> from the <maroon>warlord")
            return lines
        }
        lines.add("<str>After a fierce battle I defeated the warlord who'd stolen the orbs,")
        lines.add("<str>and reclaimed them for the gnome people.")
        if (stage < questStage("tree_gnome_village", "completed")) {
            if (get("tree_gnome_village_ceremony", 0) == 2) {
                lines.add("<navy>I should speak to <maroon>King Bolren<navy> now - hopefully he will reward me")
            } else {
                lines.add("<navy>I should return them now to <maroon>King Bolren<navy> where they belong")
            }
            return lines
        }
        lines.add("<str>I returned them to King Bolren, and was rewarded for all of my")
        lines.add("<str>help to the Gnome people in recovering the orbs.")
        lines.add("")
        lines.add("<str>I can now use the gnome's spirit tree to teleport around the world")
        lines.add("<str>to places that are linked to the spirit tree!")
        lines.add("")
        lines.add("<red>QUEST COMPLETE!")
        return lines
    }

    private fun Player.trackerLines(lines: MutableList<String>) {
        lines.add("<navy>I need to head into the <maroon>battlefield<navy> and find the <maroon>three Gnome")
        lines.add("<maroon>trackers<navy> who have the <maroon>firing coordinates<navy> and then fire the <maroon>ballista!")
        val trackers = get("tree_gnome_village_trackers", 0)
        if (trackers and 2 != 0) {
            lines.add("<navy>I know the <maroon>y<navy> coordinate")
        }
        if (trackers and 1 != 0) {
            lines.add("<navy>I know the <maroon>height<navy> coordinate")
        }
        if (trackers and 4 != 0) {
            lines.add("<navy>Unfortunately the tracker who knew the <maroon>x<navy> coordinate has gone")
            lines.add("<navy>insane, so I'll have to guess that coordinate myself")
        }
    }
}

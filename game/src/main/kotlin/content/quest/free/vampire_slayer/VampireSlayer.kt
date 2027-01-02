package content.quest.free.vampire_slayer

import content.quest.free.vampire_slayer.CountDraynor.Companion.hasVampireTools
import content.quest.quest
import content.quest.questJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

class VampireSlayer : Script {
    init {
        questJournalOpen("vampire_slayer") { journal() }
    }

    private fun Player.journal() {
        val lines = when (quest("vampire_slayer")) {
            "completed" -> listOf("<str>I defeated Count Draynor and saved Draynor Village.", "", "<red>QUEST COMPLETE!")
            "armed" -> if (get("vampire_slayer_slain", false)) {
                listOf("<navy>I have killed <maroon>Count Draynor<navy>.", "<navy>I should tell <maroon>Morgan<navy> in <maroon>Draynor Village<navy>.")
            } else {
                buildList {
                    add("<navy>I must defeat <maroon>Count Draynor<navy> in the cellar of <maroon>Draynor Manor<navy>.")
                    add("<navy>I need a <maroon>stake<navy> and <maroon>hammer<navy> to finish him off.")
                    if (!hasVampireTools()) {
                        add("<navy>Dr Harlow can replace my missing stake or stake hammer.")
                    }
                    add("<navy>Garlic from Morgan's upstairs drawers will weaken him.")
                }
            }
            "started" -> listOf(
                // https://youtu.be/a7cswRncFAo?t=79
                "", // TODO
                "<str>locals are being attacked by a terrifying vampire.",

                "<navy>I need to speak to <maroon>Dr Harlow<navy>, who can normally be found in",
                "<navy>the <maroon>Blue Moon inn<navy> in <maroon>Varrock<navy>.",
                "",
                "<navy>Morgan said I could reach the <maroon>Blue Moon in<navy>by leaving",
                "<navy>Draynor Village and heading towards Lumbridge. I need to",
                "<navy>cross the River Lum and head north to Varrock.",
                "<navy>If I enter Varrock from the south, the <maroon>Blue Moon inn<navy> will be",
                "<navy>on my right.",
            )
            else -> listOf("<navy>I can start this quest by speaking to <maroon>Morgan<navy> in", "<navy>his house in <maroon>Draynor Village<navy>.", "<navy>I will need to defeat a level 28 enemy.")
        }
        questJournal("Vampire Slayer", lines)
    }
}

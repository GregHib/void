package content.quest.member.all_fired_up

import content.quest.quest
import content.quest.questJournal
import content.quest.questStage
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * https://runescape.wiki/w/Transcript:All_Fired_Up/Journal
 */
class AllFiredUp : Script {

    init {
        questJournalOpen("all_fired_up") {
            questJournal("All Fired Up", journal())
        }
    }

    private fun Player.journal(): List<String> {
        val stage = questStage("all_fired_up")
        val lines = mutableListOf<String>()
        if (stage == 0) {
            lines += "<navy>I can start this quest by speaking to <maroon>King Roald <navy>in"
            lines += "<maroon>Varrock Palace<navy>."
            return lines
        }
        lines += "<str>I have agreed to help King Roald test the beacon network that"
        lines += "<str>he hopes will serve as an early warning system, should"
        lines += "<str>Misthalin and Asgarnia come under attack from Morytania or"
        lines += "<str>the Wilderness."
        if (stage == 10) {
            lines += "<maroon>King Roald <navy>asked me to talk to the head fire-tender, <maroon>Blaze"
            lines += "<maroon>Sharpeye<navy>, who is stationed near the <maroon>Temple of Paterdomus<navy>, at"
            lines += "<navy>the source of the <maroon>River Salve<navy>."
            return lines
        }
        lines += "<str>I've spoken with the head fire-tender, Blaze Sharpeye, who is"
        lines += "<str>stationed near the Temple of Paterdomus, at the source of the"
        lines += "<str>River Salve."
        if (stage in 20..30) {
            lines += "<maroon>Blaze <navy>has asked me to light the nearby <maroon>beacon<navy>."
            lines += beacon("beacon_river_salve", lit = stage == 30)
            return lines
        }
        lines += "<str>I've lit the beacon near Blaze by loading it with twenty logs and"
        lines += "<str>lighting them with a tinderbox."
        if (stage in 40..50) {
            lines += "<maroon>Blaze <navy>has now asked me to light the <maroon>beacon <navy>tended by <maroon>Squire"
            lines += "<maroon>Fyre<navy>, which is located just west of the Rag and Bone Man's hovel."
            lines += beacon("beacon_rag_and_bone_man", lit = stage == 50)
            return lines
        }
        lines += "<str>Blaze has now asked me to light the beacon tended by Squire"
        lines += "<str>Fyre, near the Rag and Bone Man's hovel. I've loaded it with logs"
        lines += "<str>and set it alight; it's now blazing brightly."
        if (stage in 60..70) {
            lines += "<maroon>Blaze <navy>has explained how to maintain a <maroon>beacon<navy>. When the fire"
            lines += "<navy>begins to die out, <maroon>five more logs <navy>can be added to restore a"
            lines += "<maroon>beacon <navy>to its blazing state."
            if (stage == 60) {
                lines += "<maroon>Blaze <navy>has asked me to maintain the <maroon>beacon <navy>nearest him."
            } else {
                lines += "<navy>I have maintained the <maroon>beacon <navy>near <maroon>Blaze<navy>. I should report back"
                lines += "<navy>to him and see if anything else needs to be done."
            }
            return lines
        }
        lines += "<str>Blaze has explained how to maintain a beacon. When the fire"
        lines += "<str>begins to die out, five more logs can be added to restore a"
        lines += "<str>beacon to its blazing state. I've tended the beacon near Blaze"
        lines += "<str>and have reported back to him."
        if (quest("all_fired_up") != "completed") {
            lines += "<navy>I need to talk to <maroon>King Roald <navy>in <maroon>Varrock Palace <navy>to claim my"
            lines += "<navy>reward."
            return lines
        }
        lines += "<str>I spoke to King Roald who thanked me for helping and rewarded"
        lines += "<str>me with 20,000gp and 5,500 Firemaking XP. He told me that if"
        lines += "<str>I'm able to light six, ten and all fourteen fires simultaneously,"
        lines += "<str>he'll have further rewards for me."
        lines += ""
        lines += "<red>QUEST COMPLETE!"
        return lines
    }

    private fun Player.beacon(id: String, lit: Boolean): List<String> = when {
        lit -> listOf(
            "<navy>I've placed <maroon>twenty logs <navy>on the <maroon>beacon <navy>and lit the fire with my",
            "<maroon>tinderbox<navy>. Now that it's blazing brightly, perhaps I should",
            "<navy>speak with <maroon>Blaze<navy>.",
        )
        get("${id}_state", "empty") == "loaded" -> listOf(
            "<navy>I've already added <maroon>twenty logs <navy>to the <maroon>beacon<navy>, all I need to do",
            "<navy>now is to light it with a <maroon>tinderbox<navy>.",
        )
        else -> listOf(
            "<navy>To light the <maroon>beacon<navy>, I need to add <maroon>twenty logs <navy>of the same type",
            "<navy>and light the fire with a <maroon>tinderbox<navy>.",
        )
    }
}

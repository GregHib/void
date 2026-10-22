package content.quest

import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.QuestDefinitions
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item

val quests = setOf(
    // free
    "blood_pact",
    "unstable_foundations",
    "cooks_assistant",
    "demon_slayer",
    "dorics_quest",
    "gunnars_ground",
    "the_restless_ghost",
    "rune_mysteries",
    "the_knights_sword",
    "prince_ali_rescue",
    "imp_catcher",
    "pirates_treasure",
    "ernest_the_chicken",
    "vampire_slayer",
    // members
    "biohazard",
    "creature_of_fenkenstrain",
    "druidic_ritual",
    "gertrudes_cat",
    "ghosts_ahoy",
    "hand_in_the_sand",
    "in_search_of_the_myreque",
    "jungle_potion",
    "nature_spirit",
    "plague_city",
    "priest_in_peril",
    "rum_deal",
    "lost_city",
    "tears_of_guthix",
    "tree_gnome_village",
    "the_golem",
    "zogre_flesh_eaters",
    "waterfall_quest",
    // mini-quests
    "enter_the_abyss",
    "sheep_shearer_miniquest",
)

fun Player.quest(name: String): String = this[name, "unstarted"]

fun Player.questStage(name: String): Int {
    val value = quest(name)
    val def = VariableDefinitions.get(name) ?: return 0
    return def.values.toInt(value)
}

fun questStage(name: String, stage: String): Int {
    val def = VariableDefinitions.get(name) ?: return 0
    return def.values.toInt(stage)
}

/**
 * Quests which aren't implemented yet are treated as completed so they don't block content
 */
fun questSkipped(name: String): Boolean = !quests.contains(name) && Settings["quests.requirements.skipMissing", false]

fun Player.questCompleted(name: String): Boolean {
    if (questSkipped(name)) {
        return true
    }
    return quest(name).startsWith("completed")
}

fun Player.completedAllQuests(): Boolean = quests.all { questCompleted(it) }

/**
 * Quest points available from the quests which are implemented
 */
fun questPointsTotal(definitions: QuestDefinitions): Int = quests.sumOf { definitions.getOrNull(it)?.questPoints?.coerceAtLeast(0) ?: 0 }

fun Player.questStarted(name: String): Boolean {
    if (questSkipped(name)) {
        return true
    }
    return quest(name) != "unstarted"
}

fun Player.refreshQuestJournal() {
    sendScript("quest_journal_refresh")
}

private const val QUEST_SCROLL_ID = "quest_scroll"

fun Player.questJournal(name: String, lines: List<String>) {
    interfaces.open(QUEST_SCROLL_ID)
    sendScript("quest_journal_length", lines.size + 1)
    interfaces.sendText(QUEST_SCROLL_ID, "quest_name", name)
    interfaces.sendText(QUEST_SCROLL_ID, "line0", "")
    for (i in 0..301) {
        interfaces.sendText(QUEST_SCROLL_ID, "line${i + 1}", lines.getOrNull(i) ?: "")
    }
}

fun Player.questComplete(name: String, vararg lines: String, item: String = "") {
    questComplete(name, lines.toList(), if (item == "") Item.EMPTY else Item(item))
}

fun Player.questComplete(name: String, lines: List<String>, item: Item = Item.EMPTY) {
    open("quest_complete")
    interfaces.sendText("quest_complete", "quest_name", "You have completed $name!")
    interfaces.sendText("quest_complete", "quest_points", get("quest_points", 0).toString())
    if (item != Item.EMPTY) {
        interfaces.sendItem("quest_complete", "item_slot", item)
    }
    for (i in 0 until 8) {
        interfaces.sendText("quest_complete", "line${i + 1}", lines.getOrNull(i) ?: "")
    }
}

fun Player.letterScroll(name: String, lines: List<String>) {
    if (!interfaces.open("letter_scroll")) {
        return
    }
    sendScript("message_scroll_max", lines.size + 1)
    interfaces.sendText("letter_scroll", "title", name)
    interfaces.sendText("letter_scroll", "line0", "")
    for (i in 0..87) {
        interfaces.sendText("letter_scroll", "line${i + 1}", lines.getOrNull(i) ?: "")
    }
}

fun Player.wiseOldManScroll(lines: List<String>) {
    if (!interfaces.open("wise_old_man_scroll")) {
        return
    }
    for (i in 0..16) {
        interfaces.sendText("wise_old_man_scroll", "line$i", lines.getOrNull(i) ?: "")
    }
}

fun Player.messageScroll(lines: List<String>, handwriting: Boolean = false) {
    val id = "message_scroll${if (handwriting) "_handwriting" else ""}"
    if (!interfaces.open(id)) {
        return
    }
    for (i in 0..if (handwriting) 10 else 14) {
        interfaces.sendText(id, "line$i", lines.getOrNull(i) ?: "")
    }
}

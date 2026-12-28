package content.entity.player.modal.tab

import com.github.michaelbull.logging.InlineLogger
import content.quest.questPointsTotal
import content.quest.refreshQuestJournal
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearCamera
import world.gregs.voidps.engine.client.ui.InterfaceApi
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.definition.QuestDefinitions
import world.gregs.voidps.engine.timer.Timer

class QuestJournals(
    val accounts: AccountDefinitions,
    val questDefinitions: QuestDefinitions,
) : Script {

    val logger = InlineLogger()

    init {
        playerSpawn {
            clearCamera()
            sendVariable("quest_journal_show_all")
            sendVariable("quest_journal_order")
        }

        timerStart("refresh_quest_journal") { 1 }
        timerTick("refresh_quest_journal") { Timer.CANCEL }
        timerStop("refresh_quest_journal") { refreshQuestJournal() }

        variableSet { key, _, _ ->
            if (questDefinitions.ids.containsKey(key)) {
                softTimers.start("refresh_quest_journal")
            }
        }

        interfaceOpened("quest_journals") { id ->
            interfaceOptions.unlock(id, "journals", 0 until 201, "View")
            interfaceOptions.unlockAll(id, "order", 0 until 3)
            sendVariable("quest_points")
            set("quest_points_total", questPointsTotal(questDefinitions))
            sendVariable("unstable_foundations")
        }

        interfaceOption(id = "quest_journals:journals") { (_, itemSlot) ->
            // Script 2160 creates quest rows using enum 2252, not the quest-definition id.
            // Native row 147 (struct 510) is Unstable Foundations; definition 131 is not its row.
            if (itemSlot == 147) {
                closeInterfaces()
                InterfaceApi.openQuestJournal(this, "unstable_foundations")
                return@interfaceOption
            }
            val quest = questDefinitions.getOrNull(itemSlot)
            if (quest == null) {
                logger.warn { "Unknown quest $itemSlot" }
                return@interfaceOption
            }
            closeInterfaces()
            InterfaceApi.openQuestJournal(this, quest.stringId)
        }

        interfaceOption("Filter quests", "quest_journals:filter") {
            toggle("quest_journal_show_all")
        }

        interfaceOption(id = "quest_journals:order") {
            val type = when (it.itemSlot) {
                0 -> "free_members"
                1 -> "progress"
                2 -> "difficulty"
                else -> return@interfaceOption
            }
            if (get("quest_journal_order", "free_members") == type) {
                toggle("quest_journal_reversed")
            } else {
                set("quest_journal_reversed", false)
                set("quest_journal_order", type)
            }
        }
    }
}

package content.quest.member.meeting_history

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.random
import world.gregs.voidps.type.Tile

/**
 * Source: "Meeting History" page of the RuneScape Wiki, January 2011
 */
class MeetingHistory : Script {

    init {
        itemOption("Rub", "enchanted_key_meeting_history") {
            rub()
        }

        itemOption("Feel", "enchanted_key_meeting_history") {
            message(if (tile in Areas["meeting_history_present"]) "The key is steaming." else "The key is cold.") // TODO proper messages
        }

        npcOperate("Talk-to", "sarah_meeting_history") {
            npc<Sad>("Hello again. *cough*") // TODO proper message
            choice {
                option<Quiz>("Can you tell me about Herblore?") {
                    // TODO proper message
                    set("meeting_history_again_task", true)
                    npc<Neutral>("My father taught me that mixing the right leaves can ease almost any cough.") // TODO proper message
                }
                option<Neutral>("Goodbye.")
            }
        }

        npcOperate("Talk-to", "jorral_outpost") {
            if (!questCompleted("meeting_history") || ownsItem("enchanted_key_meeting_history")) {
                npc<Neutral>("I'm rather busy with my research at the moment.") // TODO Making History and Meeting History
                return@npcOperate
            }
            player<Sad>("I've lost the enchanted key.") // TODO proper message
            if (!inventory.add("enchanted_key_meeting_history")) {
                npc<Neutral>("I have it here, but you've no room for it.") // TODO proper message
                return@npcOperate
            }
            item("enchanted_key_meeting_history", "Jorral gives you the enchanted key.") // TODO proper message
        }
    }

    private suspend fun Player.rub() {
        val past = tile in Areas["meeting_history_past_a"] || tile in Areas["meeting_history_past_b"]
        if (!past && (!questCompleted("meeting_history") || tile !in Areas["meeting_history_present"])) {
            message("Nothing interesting happens.")
            return
        }
        if (!past && (!equipment.isEmpty() || inventory.items.any { it.isNotEmpty() && !it.id.startsWith("enchanted_key") })) {
            message("You can't take anything else with you to the past.") // TODO proper message
            return
        }
        choice("Which part of the key would you like to rub?") {
            // TODO proper interface
            option("Past A.") {
                travel("meeting_history_past_a_arrival")
            }
            option("Past B.") {
                travel("meeting_history_past_b_arrival")
            }
            if (past) {
                option("The present.") {
                    tele(PRESENT)
                }
            }
        }
    }

    private fun Player.travel(area: String) {
        tele(Areas[area].random(this) ?: return)
    }

    private companion object {
        val PRESENT = Tile(2589, 3361)
    }
}

package content.area.kandarin.ardougne.witchaven

import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.move.tele

/**
 * Way to the rubium mine
 * Source: "Witchaven Dungeon" and "Kennith's Concerns" pages of the RuneScape Wiki, January 2011
 */
class WitchavenMine : Script {

    init {
        objectOperate("Push", "witchaven_dungeon_wall") {
            if (!questCompleted("slug_menace")) {
                message("Nothing interesting happens.")
                return@objectOperate
            }
            message("The wall slides open and you walk through.") // TODO proper message
            tele(2323, 5104)
        }

        npcOperate("Talk-to", "witchaven_villager_witchaven_4") {
            if (tile.y < 5000) {
                npc<Neutral>("Good day to you.") // TODO proper message
                return@npcOperate
            }
            if (!questCompleted("kenniths_concerns")) {
                npc<Neutral>("We're working on a surprise. You can't come in.") // TODO Kennith's Concerns
                return@npcOperate
            }
            npc<Neutral>("The mine is open to you.") // TODO proper message
            tele(2629, 4888)
        }
    }
}

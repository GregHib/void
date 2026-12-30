package content.area.fremennik_province.rellekka

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import content.quest.questStarted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class Askeladden : Script {

    init {
        npcOperate("Talk-to", "askeladden_rellekka") {
            player<Happy>("Hello again Askeladden.")
            if (!questStarted("fremennik_trials") || ownsItem("pet_rock")) {
                npc<Happy>("Hey there buddy!") // TODO proper message
                return@npcOperate
            }
            player<Quiz>("Do you have any spare rocks then?")
            if (!inventory.add("pet_rock")) {
                npc<Neutral>("Sure thing buddy, but you've got no room for one.") // TODO proper message
                return@npcOperate
            }
            item("pet_rock", "Askeladden gives you a pet rock.") // TODO proper message
        }
    }
}

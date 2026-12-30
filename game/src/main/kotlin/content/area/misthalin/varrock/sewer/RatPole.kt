package content.area.misthalin.varrock.sewer

import content.entity.player.bank.ownsItem
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import content.quest.questCompleted
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace

/**
 * Source: "Rat pole" page of the RuneScape Wiki, January 2011
 */
class RatPole : Script {

    init {
        itemOption("Remove-rat", "rat_pole_#", "*") { (item, slot, inventory) ->
            val rats = item.id.removePrefix("rat_pole_").toInt()
            inventories.inventory(inventory).replace(slot, item.id, "rat_pole_${rats - 1}")
        }

        npcOperate("Talk-to", "phingspet_varrock_sewers,grimesquit_varrock_sewers") {
            if (!questCompleted("ratcatchers")) {
                npc<Neutral>("What do you want? Can't you see we're busy?") // TODO Ratcatchers
                return@npcOperate
            }
            npc<Happy>("Hello again, rat catcher.") // TODO proper message
            choice {
                if ((0..6).none { ownsItem("rat_pole_$it") }) {
                    option<Quiz>("I've lost my rat pole. Could I have another?") {
                        // TODO proper message
                        if (!inventory.add("rat_pole_0")) {
                            npc<Neutral>("You've no room for it.") // TODO proper message
                            return@option
                        }
                        item("rat_pole_0", "You're given an empty rat pole.") // TODO proper message
                    }
                }
                option<Neutral>("I was just passing by.") // TODO proper message
            }
        }
    }
}

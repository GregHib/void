package content.area.kandarin.ardougne.witchaven

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class EzekialLovecraft : Script {

    init {
        npcOperate("Talk-to", "ezekial_lovecraft*") {
            npc<Happy>("Hello there. Can I interest you in some fishing tackle?") // TODO proper message
            choice {
                option<Happy>("Let me see what you've got.") {
                    // TODO proper message
                    openShop("harrys_fishing_shop")
                }
                if (inventory.contains("rubium")) {
                    option<Quiz>("Would you like to buy some rubium?") {
                        // TODO proper message
                        sellRubium()
                    }
                }
                option<Neutral>("No, thanks.")
            }
        }

        // TODO inventory of Lovecraft's Tackle is unknown, it sold all normal fishing equipment
        npcOperate("Shop", "ezekial_lovecraft*") {
            openShop("harrys_fishing_shop")
        }

        itemOnNPCOperate("rubium", "ezekial_lovecraft*") { (target) ->
            talkWith(target)
            sellRubium()
        }
    }

    /**
     * Source: "Rubium" page of the RuneScape Wiki, January 2011
     */
    private suspend fun Player.sellRubium() {
        val count = inventory.count("rubium")
        val sold = inventory.transaction {
            remove("rubium", count)
            add("coins", count * 10)
        }
        if (sold) {
            set("volatile_valuables_task", true)
            npc<Happy>("Splendid! Here's ${count * 10} coins.") // TODO proper message
        }
    }
}

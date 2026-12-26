package content.area.misthalin.varrock

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.item
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class FancyDressShopOwner : Script {

    init {
        npcOperate("Talk-to", "fancy_dress_shop_owner") { (target) ->
            npc<Happy>("Now you look like someone who goes to a lot of fancy dress parties.")
            choice {
                option<Quiz>("Errr... what are you saying exactly?") {
                    npc<Happy>("I'm just saying that perhaps you would like to peruse my selection of garments.")
                    openShop(target.def["shop"])
                }
                option<Quiz>("Can you make clothing suitable for hunting in?") {
                    makeCape()
                }
                option<Neutral>("No thanks.")
            }
        }

        itemOnNPCOperate("dashing_kebbit_fur", "fancy_dress_shop_owner") { (target) ->
            talkWith(target)
            makeCape()
        }
    }

    // TODO the rest of the custom fur clothing stock and its interface
    // Cost: "Varrock achievements" page of the RuneScape Wiki, January 2011
    private suspend fun Player.makeCape() {
        npc<Happy>("Certainly. Bring me two dashing kebbit furs and 800 coins and I can make you a spottier cape.") // TODO proper message
        val made = inventory.transaction {
            remove("dashing_kebbit_fur", 2)
            remove("coins", 800)
            add("spottier_cape")
        }
        if (!made) {
            npc<Sad>("You don't seem to have what I need with you.") // TODO proper message
            return
        }
        item("spottier_cape", "The shop owner makes you a spottier cape.") // TODO proper message
        set("lighten_up_task", true)
    }
}

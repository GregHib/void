package content.area.kandarin.seers_village

import content.achievement.Tasks
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.chat.noInterest
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

class ForestersArmsCider : Script {

    init {
        itemOnNPCOperate("cider", "man*,woman*") { (target) ->
            if (tile !in Areas["foresters_arms"]) {
                noInterest()
                return@itemOnNPCOperate
            }
            if (!inventory.remove("cider")) {
                return@itemOnNPCOperate
            }
            message("You give them a glass of cider.") // TODO proper message
            target.say("Cheers!") // TODO proper message
            Tasks.count(this, "happy_hour_task", 5)
        }
    }
}

package content.area.kandarin.catherby

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.type.random

class Aquarium : Script {

    init {
        objectOperate("Fish-in", "aquarium_catherby") {
            if (!inventory.contains("tiny_net") || !inventory.contains("fishbowl_seaweed")) {
                message("You need a tiny net and a fishbowl with seaweed in to catch a fish.") // TODO proper message
                return@objectOperate
            }
            anim("fish_small_fishing_net")
            delay(3)
            clearAnim()
            val fish = listOf("fishbowl_blue", "fishbowl_green", "fishbowl_red").random(random)
            if (inventory.replace("fishbowl_seaweed", fish)) {
                message("You catch a tiny fish and put it in your fishbowl.") // TODO proper message
                set("at_least_it_doesnt_need_walking_task", true)
            }
        }
    }
}

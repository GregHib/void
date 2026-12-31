package content.entity.obj

import content.activity.treasure_trails.ClueScroll
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

class Crates : Script {

    init {
        objectOperate("Search", "crate_307") { (target) ->
            if (ClueScroll.search(this, target)) {
                return@objectOperate
            }
            message("You search the crates but find nothing.")
        }
    }
}

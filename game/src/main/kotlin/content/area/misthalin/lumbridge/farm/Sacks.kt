package content.area.misthalin.lumbridge.farm

import content.activity.treasure_trails.ClueScroll
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

class Sacks : Script {
    init {
        // both rs3 and osrs has this same message.
        objectOperate("Search", "sacks_*") { (target) ->
            if (ClueScroll.search(this, target)) {
                return@objectOperate
            }
            message("There's nothing interesting in these sacks.")
        }
    }
}

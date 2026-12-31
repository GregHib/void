package content.entity.obj

import content.activity.treasure_trails.ClueScroll
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message

class Boxes : Script {

    init {
        objectOperate("Search", "lumbridge_boxes") { (target) ->
            if (ClueScroll.search(this, target)) {
                return@objectOperate
            }
            message("There is nothing interesting in these boxes.")
        }
    }
}

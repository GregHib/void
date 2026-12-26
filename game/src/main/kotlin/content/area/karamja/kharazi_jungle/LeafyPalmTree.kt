package content.area.karamja.kharazi_jungle

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.timer.toTicks
import java.util.concurrent.TimeUnit

class LeafyPalmTree : Script {

    init {
        objectOperate("Shake", "leafy_palm_tree") { (target) ->
            anim("pull_lever")
            message("You give the palm tree a good shake.") // TODO proper message
            delay(2)
            if (hasClock("palm_tree_${target.tile.id}")) {
                message("There are no more leaves to shake down.") // TODO proper message
                return@objectOperate
            }
            start("palm_tree_${target.tile.id}", TimeUnit.SECONDS.toTicks(30)) // TODO unknown, guessed
            FloorItems.add(tile, "palm_leaf", disappearTicks = 300, owner = this)
            message("A palm leaf falls down.") // TODO proper message
        }
    }
}

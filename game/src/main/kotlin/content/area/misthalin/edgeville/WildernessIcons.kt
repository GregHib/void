package content.area.misthalin.edgeville

import content.minigame.bounty_hunter.bountyWorld
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open

class WildernessIcons : Script {

    init {
        interfaceOpened("wilderness_skull") { id ->
            interfaces.sendSprite(id, "right_skull", 439)
            interfaces.sendSprite(id, "left_skull", 439)
        }

        interfaceRefresh("wilderness_skull") { id ->
            // The target panel takes up the right side in bounty worlds
            val left = interfaces.resizable || bountyWorld
            interfaces.sendVisibility(id, "right_side", !left)
            interfaces.sendVisibility(id, "left_side", left)
        }

        variableSet("in_wilderness") { _, _, to ->
            if (to == true) {
                options.set(1, "Attack")
                open("wilderness_skull")
            } else if (to == null) {
                // Bounty worlds only take it away once any fight they left with is over
                if (!bountyWorld) {
                    options.remove("Attack")
                }
                close("wilderness_skull")
            }
        }
    }
}

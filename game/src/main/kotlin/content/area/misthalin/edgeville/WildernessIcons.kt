package content.area.misthalin.edgeville

import content.minigame.bounty_hunter.bountyWorld
import content.minigame.bounty_hunter.playerKillingWorld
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
            interfaces.sendVisibility(id, "right_side", !bountyWorld)
            interfaces.sendVisibility(id, "left_side", bountyWorld)
        }

        variableSet("in_wilderness") { _, _, to ->
            if (to == true) {
                options.set(1, "Attack")
                open("wilderness_skull")
            } else if (to == null) {
                // Bounty and PvP worlds only take it away once any fight they left with is over
                if (!playerKillingWorld) {
                    options.remove("Attack")
                }
                close("wilderness_skull")
            }
        }
    }
}

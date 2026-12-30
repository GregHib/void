package content.area.asgarnia.falador

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * The hairdresser's pet chinchompa
 */
class Ridgeley : Script {

    init {
        itemOnObjectOperate("cheese", "treadmill_falador") {
            if (inventory.remove("cheese")) {
                message("You feed Ridgeley the cheese.") // TODO proper message
                set("chinchompa_powered_task", true)
            }
        }
    }
}

package content.minigame.soul_wars

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHints
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

/**
 * "Within the game, useful features such as directional arrows and interface information are displayed. These can
 * be toggled on and off by using the 'Game-help' option on this book." - Soul Wars guide
 *
 * Nothing found shows what the arrows pointed at, so the one here leads a player holding soul fragments to the obelisk.
 */
class SoulWarsHelp : Script {
    init {
        itemOption("Game-help", "soul_wars_guide") {
            if (toggle("soul_wars_help_off")) {
                message("In-game help is now off.") // TODO proper message
            } else {
                message("In-game help is now on.") // TODO proper message
            }
            point()
        }

        inventoryUpdated("inventory") { _, _ ->
            point()
        }
    }

    private fun Player.point() {
        val show = contains("soul_wars_team") && !get("soul_wars_help_off", false) && inventory.contains("soul_fragment")
        if (show == get("soul_wars_help_arrow", false)) {
            return
        }
        set("soul_wars_help_arrow", show)
        if (show) {
            markHint(OBELISK)
        } else {
            clearHints()
        }
    }

    companion object {
        private val OBELISK = Tile(1886, 3231)
    }
}

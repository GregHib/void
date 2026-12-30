package content.minigame.fist_of_guthix

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player

/**
 * Overlay shown in the lobby and waiting room with a player's rating and anything they can't take into the arena
 */
class FogLobby : Script {

    init {
        for (area in listOf("fist_of_guthix_lobby", "fist_of_guthix_waiting_room")) {
            entered(area) {
                show()
            }

            exited(area) {
                if (!inside()) {
                    close(OVERLAY)
                }
            }
        }

        // Long emotes were used to skip being matched with an opponent
        entered("fist_of_guthix_waiting_room") {
            set("no_emote_message", "You are not here to do this.") // TODO proper message
        }

        exited("fist_of_guthix_waiting_room") {
            clear("no_emote_message")
        }

        // Fading back in after Fiara's tour takes the overlay's place
        interfaceClosed("fade_in") {
            if (inside()) {
                show()
            }
        }

        inventoryUpdated("inventory") { _, _ ->
            refresh()
        }

        inventoryUpdated("worn_equipment") { _, _ ->
            refresh()
        }

        variableSet("fist_of_guthix_rating") { _, _, _ ->
            refresh()
        }
    }

    private fun Player.show() {
        open(OVERLAY)
        val waiting = tile in Areas["fist_of_guthix_waiting_room"]
        interfaces.sendVisibility(OVERLAY, "status_box", waiting)
        if (waiting) {
            interfaces.sendText(OVERLAY, "status", "Please wait...")
        }
        refresh()
    }

    private fun Player.refresh() {
        if (!interfaces.contains(OVERLAY)) {
            return
        }
        interfaces.sendText(OVERLAY, "rating", "Rating: ${get("fist_of_guthix_rating", 0)}")
        // Supplies given in the waiting room are fine
        val forbidden = if (tile in Areas["fist_of_guthix_waiting_room"]) null else FogSupplies.forbidden(this)
        interfaces.sendVisibility(OVERLAY, "forbidden_item_box", forbidden != null)
        if (forbidden != null) {
            interfaces.sendText(OVERLAY, "forbidden_item", "The following item is not allowed in the arena: ${forbidden.def.name}")
        }
    }

    private fun Player.inside() = tile in Areas["fist_of_guthix_lobby"] || tile in Areas["fist_of_guthix_waiting_room"]

    private companion object {
        const val OVERLAY = "fist_of_guthix_waiting"
    }
}

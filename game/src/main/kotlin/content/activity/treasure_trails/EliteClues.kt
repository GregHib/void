package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.encode.HintType

/**
 * Clues which lead to one of many places in a region, either by scanning for it or following a compass.
 */
class EliteClues(val trail: TreasureTrail) : Script {

    init {
        itemOption("Scan", "clue_scroll_elite*") { (item) ->
            scan(this, item.id)
        }

        itemOption("Read", "clue_scroll_elite_22") { (item) ->
            openCompass(this, item.id)
        }

        interfaceOption("Close", "clue_compass:close") {
            close("clue_compass")
        }

        interfaceOption("Face-north", "clue_compass:north") {
            faceNorth(this)
        }
    }

    /**
     * https://runescape.wiki/w/Treasure_Trails/Guide/Scans
     */
    private fun scan(player: Player, clue: String) {
        val spot = trail.spot(player, clue)
        player.clearHint(HintType.TILE)
        if (player.tile.within(spot, Tables.int("elite_clues.$clue.range"))) {
            player.markHint(spot)
            return
        }
        if (player.tile.level != spot.level && player.tile.within(spot.copy(level = player.tile.level), Tables.int("elite_clues.$clue.range"))) {
            player.message("The orb glows as you scan. Try scanning a different level.") // TODO proper message
            return
        }
        player.message("The orb glows as you scan, but nothing is in range.") // TODO proper message
    }

    /**
     * https://runescape.wiki/w/Treasure_Trails/Guide/Compass
     */
    private fun openCompass(player: Player, clue: String) {
        val spot = trail.spot(player, clue)
        player.open("clue_compass")
        player["clue_compass_spot"] = spot.level shl 28 or (spot.x shl 14) or spot.y
        faceNorth(player)
        // The client applies variables after running scripts
        player.queue("clue_compass", 1) {
            sendScript("clue_compass", component("needle"), component("marker"))
        }
    }

    private fun faceNorth(player: Player) {
        player.turnCamera(NORTH_PITCH, 0)
    }

    private fun component(id: String): Int = InterfaceDefinitions.getComponent("clue_compass", id)!!.id

    private companion object {
        private const val NORTH_PITCH = 128
    }
}

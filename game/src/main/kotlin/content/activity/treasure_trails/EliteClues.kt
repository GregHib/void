package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.clearHint
import world.gregs.voidps.engine.client.markHint
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.turnCamera
import world.gregs.voidps.engine.client.ui.chat.plural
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

        dropped("clue_scroll_elite*") {
            clearHint(HintType.TILE)
        }

        playerDeath {
            if (contains("elite_clue_spot")) {
                clearHint(HintType.TILE)
            }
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
        val range = Tables.int("elite_clues.$clue.range")
        player.clearHint(HintType.TILE)
        if (player.tile.within(spot, range)) {
            player.markHint(spot)
            player.message("The orb glows as you scan. You are in range of the coordinate!")
            player.message("The coordinate is ${player.tile.distanceTo(spot)} ${"pace".plural(player.tile.distanceTo(spot))} away.")
            return
        }
        if (player.tile.level != spot.level && player.tile.within(spot.copy(level = player.tile.level), range)) {
            player.message("The orb glows then flickers as you scan. Try scanning a different level.")
            return
        }
        player.message("You are too far away and nothing scans.")
        player.message("Reminder: The scan range of this orb is $range paces.")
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

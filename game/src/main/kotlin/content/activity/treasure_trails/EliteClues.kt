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
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.network.login.protocol.encode.HintType
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Clues which lead to one of many places in a region, either by scanning for it or following a compass.
 */
class EliteClues : Script {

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
        val spot = player.clueSpot(clue)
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
        val spot = player.clueSpot(clue)
        player.open("clue_compass")
        player["clue_compass_spot"] = spot.id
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

    companion object {
        private const val NORTH_PITCH = 128

        /**
         * Where an elite [clue] leads, picked the first time it's needed or when the last was for a clue since lost
         */
        fun Player.clueSpot(clue: String): Tile {
            val spots = EnumDefinitions.get(Tables.string("elite_clues.$clue.spots")).map!!.values.map {
                val packed = it as Int
                Tile(packed shr 14 and 0x3fff, packed and 0x3fff, packed shr 28)
            }
            val current: Int? = get("elite_clue_spot")
            if (current != null && Tile(current) in spots) {
                return Tile(current)
            }
            val spot = spots.random(random)
            set("elite_clue_spot", spot.id)
            return spot
        }

        /**
         * Every elite clue has one of a puzzle box, celtic knot or wizard to get past; how common each is isn't documented.
         */
        fun Player.clueObstacle(): String = getOrPut("elite_clue_obstacle") { listOf("puzzle_box", "celtic_knot", "wizard").random(random) }

        /**
         * The puzzle keeping an elite scroll box or casket shut
         */
        fun Player.clueSeal(): String {
            val seals = listOf("puzzle_box", "celtic_knot")
            if (get("elite_clue_obstacle", "") !in seals) {
                set("elite_clue_obstacle", seals.random(random))
            }
            return get("elite_clue_obstacle", "")
        }

        fun Player.unsealClue() {
            clear("elite_clue_obstacle")
            for (type in listOf("scroll_box_elite", "casket_elite")) {
                if (inventory.replace("puzzle_$type", type)) {
                    return
                }
            }
        }
    }
}

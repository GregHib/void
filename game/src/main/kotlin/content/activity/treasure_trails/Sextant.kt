package content.activity.treasure_trails

import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.closeMenu
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.math.abs

/**
 * Works out a position once the sun is lined up with the horizon.
 * https://runescape.wiki/w/Sextant
 */
class Sextant : Script {

    init {
        itemOption("Look through", "sextant") {
            if (contains("house_owner")) {
                statement("The sextant doesn't seem to work here.")
                return@itemOption
            }
            if (!onSurface(tile)) {
                statement("You can't use the sextant underground.")
                return@itemOption
            }
            set("sextant_horizon", random.nextInt(1, HORIZON_POSITIONS + 1))
            set("sextant_sun", random.nextInt(1, SUN_POSITIONS + 1))
            open("clue_sextant")
            refresh(this)
        }

        interfaceOption("Tilt Up", "clue_sextant:tilt_up") {
            move(this, "sextant_horizon", 1, HORIZON_POSITIONS)
        }

        interfaceOption("Tilt Down", "clue_sextant:tilt_down") {
            move(this, "sextant_horizon", -1, HORIZON_POSITIONS)
        }

        interfaceOption("Left", "clue_sextant:left") {
            move(this, "sextant_sun", -1, SUN_POSITIONS)
        }

        interfaceOption("Right", "clue_sextant:right") {
            move(this, "sextant_sun", 1, SUN_POSITIONS)
        }

        interfaceOption("Get Location", "clue_sextant:location") {
            locate(this)
        }

        interfaceOption("Close", "clue_sextant:close") {
            closeMenu()
        }
    }

    private fun move(player: Player, variable: String, change: Int, max: Int) {
        player[variable] = (player[variable, 1] + change).coerceIn(1, max)
        refresh(player)
    }

    private fun refresh(player: Player) {
        val horizon = player["sextant_horizon", 1]
        val sun = player["sextant_sun", 1]
        player.interfaces.sendAnimation("clue_sextant", "frame", "sextant_frame_$horizon")
        player.interfaces.sendAnimation("clue_sextant", "arm", "sextant_arm_$sun")
        player.interfaces.sendPosition("clue_sextant", "horizon", HORIZON_X, HORIZON_Y + (horizon - HORIZON_CENTRE) * HORIZON_STEP)
        player.interfaces.sendPosition("clue_sextant", "sun", SUN_X, SUN_Y + (sun - SUN_CENTRE) * SUN_STEP)
    }

    private suspend fun locate(player: Player) {
        if (player["sextant_horizon", 1] != HORIZON_CENTRE) {
            player.message("You need to get the horizon in the middle of the eye piece.")
            return
        }
        if (player["sextant_sun", 1] != SUN_CENTRE) {
            player.message("You need to get the sun in the middle of the eye piece.")
            return
        }
        if (!player.inventory.contains("watch") || !player.inventory.contains("chart")) {
            player.statement("You need a watch and navigator's chart to work out your location.")
            return
        }
        player.statement("The sextant displays:<br>${coordinates(player.tile)}")
    }

    private fun coordinates(tile: Tile): String {
        val (north, east) = minutes(tile)
        return "${degrees(north)} ${if (north < 0) "south" else "north"}<br>${degrees(east)} ${if (east < 0) "west" else "east"}"
    }

    private fun degrees(minutes: Int) = "${(abs(minutes) / 60).toString().padStart(2, '0')} degrees ${(abs(minutes) % 60).toString().padStart(2, '0')} minutes"

    companion object {
        private const val HORIZON_POSITIONS = 15
        private const val HORIZON_CENTRE = 8
        private const val HORIZON_X = 370
        private const val HORIZON_Y = 33
        private const val HORIZON_STEP = 10
        private const val SUN_POSITIONS = 58
        private const val SUN_CENTRE = 29
        private const val SUN_X = 409
        private const val SUN_Y = 131
        private const val SUN_STEP = 4
        private const val MINUTES_PER_TILE = 1875
        private val OBSERVATORY = Tile(2440, 3161)
        private val SURFACE_X = 2048..3903
        private val SURFACE_Y = 2496..4159

        fun onSurface(tile: Tile) = tile.x in SURFACE_X && tile.y in SURFACE_Y

        /**
         * Minutes north and east of the observatory, negative when south or west. Tiles are 1.875 minutes apart.
         */
        fun minutes(tile: Tile) = (tile.y - OBSERVATORY.y) * MINUTES_PER_TILE / 1000 to (tile.x - OBSERVATORY.x) * MINUTES_PER_TILE / 1000
    }
}

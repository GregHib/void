package content.minigame.fist_of_guthix

import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.Death
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile

enum class FogStage {
    /** Placed in the arena, unable to move until the round starts */
    Countdown,
    Hunt,

    /** A round is over and the next one, or the results, are about to follow */
    Break,
    Finished,
}

/**
 * One player's part of a match
 */
class FogSide(val player: Player) {
    var start: Tile = Tile.EMPTY
    var charges = 0
    var playedHunted = false

    /** Set while dying and until the player is back on their feet */
    var death: Death.OnDeath? = null

    /** Number of times the stone has charged */
    var pulses = 0

    /** Name of the house the player is inside, if any */
    var house: String? = null
    var houseTicks = 0
}

/**
 * Shared state for one match between two players, stored on both as "fist_of_guthix_match"
 */
class FogMatch(first: Player, second: Player) {
    val sides = listOf(FogSide(first), FogSide(second))
    var stage = FogStage.Countdown
    var round = 0
    var hunted = sides.first()

    /** Ticks spent in the current stage */
    var ticks = 0

    val hunter: FogSide
        get() = other(hunted)

    fun side(player: Player): FogSide = if (sides[0].player === player) sides[0] else sides[1]

    fun other(side: FogSide): FogSide = if (sides[0] === side) sides[1] else sides[0]

    fun opponent(player: Player): Player = other(side(player)).player

    fun isHunted(player: Player): Boolean = hunted.player === player

    /**
     * Both players only see their own charges, even when they're the hunter https://youtu.be/suDefmvoGrI?t=102
     */
    fun refreshCharges() {
        for (side in sides) {
            side.player["fist_of_guthix_charges"] = side.charges
            side.player["fist_of_guthix_opponent_charges"] = other(side).charges
            side.player.interfaces.sendText("fist_of_guthix", "charge", "Charge: ${side.charges}")
        }
    }

    /**
     * The hunted fight with a fraction of their [level], less the closer they are to the fist.
     * Their stats still look full, so how much is lost was never known; standing in the centre "the Hunter will
     * successfully hit more then 90% of the time" https://www.tip.it/runescape/pages/view/fist_of_guthix.htm
     */
    fun weaken(player: Player, level: Int): Int {
        if (!isHunted(player)) {
            return level
        }
        val percent = when (charge(player.tile)) {
            28 -> 50
            21 -> 60
            15 -> 70
            10 -> 80
            6 -> 85
            else -> 90
        }
        return level * percent / 100
    }

    /**
     * How much a stone gathers on [tile]
     */
    fun charge(tile: Tile): Int = CHARGES.firstOrNull { tile in Areas["fist_of_guthix_charge_$it"] } ?: OUTER_CHARGE

    private companion object {
        const val OUTER_CHARGE = 3
        val CHARGES = listOf(28, 21, 15, 10, 6)
    }
}

val Player.fogMatch: FogMatch?
    get() = get("fist_of_guthix_match")

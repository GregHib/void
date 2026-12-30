package content.minigame.great_orb_project

import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_END
import content.minigame.great_orb_project.GreatOrbProject.Companion.ROUND_START
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.type.Tile

/**
 * The state of one game, a new one starts gathering players once the last has set off to the Air Altar.
 */
class GreatOrbProjectGame {
    val yellow = mutableListOf<Player>()
    val green = mutableListOf<Player>()
    val altars: List<RowDefinition> = Tables.get("great_orb_project_altars").rows().filter { World.members || it.boolOrNull("members") != true }

    /**
     * Index of the current altar, -1 while waiting for players
     */
    var altar = -1

    /**
     * Ticks since the portal to the current altar opened, or left until the first one does
     */
    var clock = 0
    var yellowScore = 0
    var greenScore = 0

    /**
     * The team which won each altar so far, empty for a tie
     */
    val winners = mutableListOf<String>()
    val orbs = mutableListOf<NPC>()
    val barriers = mutableListOf<GameObject>()
    var portal: NPC? = null

    val players: List<Player>
        get() = yellow + green

    val started: Boolean
        get() = altar >= 0

    val inRound: Boolean
        get() = started && clock in ROUND_START until ROUND_END

    val current: RowDefinition
        get() = altars[altar]

    fun team(colour: String) = if (colour == "yellow") yellow else green

    fun score(colour: String) = if (colour == "yellow") yellowScore else greenScore

    fun wins(colour: String) = winners.count { it == colour }

    /**
     * Whether [tile] is in the temple of the current altar
     */
    fun inTemple(tile: Tile) = started && tile.region == current.tile("altar").region

    companion object {
        const val ALTAR_SIZE = 3

        fun opponent(colour: String) = if (colour == "yellow") "green" else "yellow"
    }
}

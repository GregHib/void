package content.minigame.soul_wars

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.type.choice
import content.minigame.soul_wars.SoulWars.Companion.leave
import org.rsmod.game.pathfinder.StepValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.Death.OnDeath
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.removeToLimit
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Dying in a game, the time spent as a ghost and the barriers out of the graveyards
 * https://runescape.wiki/w/Soul_Wars?oldid=4447092
 */
class SoulWarsDeath : Script {
    init {
        playerDeath { onDeath ->
            died(onDeath)
        }

        // Entering the graveyard isn't enough to go by, as a player can die in the one they come back to
        moved {
            if (contains("soul_wars_ghost") && !softTimers.contains("soul_wars_ghost") && GRAVEYARDS.any { tile in Areas["soul_wars_$it"] }) {
                softTimers.start("soul_wars_ghost")
                // Death stops every timer
                softTimers.start("soul_wars_activity")
            }
        }

        timerStart("soul_wars_ghost") {
            transform("soul_wars_ghost")
            GHOST_TICKS
        }

        timerTick("soul_wars_ghost") { Timer.CANCEL }

        timerStop("soul_wars_ghost") {
            clearTransform()
            clear("soul_wars_ghost")
        }

        objectOperate("Pass", "soul_wars_base_barrier_blue") { (target) ->
            pass(target, inside = tile.x > target.tile.x, dx = 1)
        }

        objectOperate("Pass", "soul_wars_base_barrier_red") { (target) ->
            pass(target, inside = tile.x < target.tile.x, dx = -1)
        }

        objectOperate("Pass", "soul_wars_graveyard_barrier_west*") { (target) ->
            pass(target, inside = tile.y < target.tile.y, dy = -1)
        }

        objectOperate("Pass", "soul_wars_graveyard_barrier_east*") { (target) ->
            pass(target, inside = tile.y > target.tile.y, dy = 1)
        }

        objectOperate("Leave-game", "soul_wars_exit_portal_*") {
            // TODO proper messages
            choice {
                option("Yes, leave. (You won't receive any rewards for doing so)") {
                    leave(deserted = true) ?: return@option
                    tele(SoulWars.LOBBY)
                }
                option("Nevermind.")
            }
        }
    }

    private fun Player.died(onDeath: OnDeath) {
        val team = SoulWars.team(this) ?: return
        onDeath.dropItems = false
        val graveyard = respawn(team)
        val steps = get<StepValidator>()
        // Somewhere other than where they died, or they wouldn't have moved
        onDeath.teleport = graveyard.filter { it != tile && steps.canFit(it, collision, size, blockMove) }.random(random)
        dropSupplies()
        set("soul_wars_ghost", true)
        // "Dying raises the bar by 50%" https://runescape.wiki/w/Soul_Wars/Guide?oldid=4194845
        SoulWarsActivity.add(this, 500)
    }

    /**
     * Barriers only let players out, the tile inside is [dx], [dy] from the barrier
     */
    private suspend fun Player.pass(target: GameObject, inside: Boolean, dx: Int = 0, dy: Int = 0) {
        if (!inside) {
            // https://youtu.be/JkBglTUArwI
            message("You can only exit this sanctuary, not enter it.")
            return
        }
        if (contains("soul_wars_ghost")) {
            // https://youtu.be/yWtNM5GsuR4?t=89
            message("If you die, you must wait 15 seconds before you can rejoin the battle.")
            return
        }
        walkOverDelay(target.tile.add(dx, dy))
        walkOverDelay(target.tile)
    }

    /**
     * "The graveyard closest to where they died, provided that the team controls it", otherwise the one in their base
     */
    private fun Player.respawn(team: String) = GRAVEYARDS
        .filter { it == "${team}_base_graveyard" || SoulWars.owner(it) == team }
        .map { Areas["soul_wars_$it"] }
        .minBy { it.random().distanceTo(tile) }

    /**
     * Bones and soul fragments are left where the player died for anyone to take, a new set of bones with them.
     * Everything from the supply tables is lost
     */
    private fun Player.dropSupplies() {
        val bones = inventory.count("bones_soul_wars")
        val fragments = inventory.count("soul_fragment")
        for (item in listOf("bones_soul_wars", "soul_fragment", "bandages_soul_wars", "barricade_soul_wars", "explosive_potion_soul_wars")) {
            inventory.removeToLimit(item, Int.MAX_VALUE)
        }
        val tile: Tile = tile
        for (i in 0..bones) {
            FloorItems.add(tile, "bones_soul_wars", revealTicks = FloorItems.IMMEDIATE, disappearTicks = DROP_TICKS)
        }
        if (fragments > 0) {
            FloorItems.add(tile, "soul_fragment", fragments, revealTicks = FloorItems.IMMEDIATE, disappearTicks = DROP_TICKS)
        }
    }

    companion object {
        private const val GHOST_TICKS = 25 // "You become a ghost for 15 seconds"
        private const val DROP_TICKS = 200 // Guessed
        private val GRAVEYARDS = listOf("blue_base_graveyard", "red_base_graveyard", "east_graveyard", "west_graveyard")
    }
}

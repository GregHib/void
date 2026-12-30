package content.minigame.great_orb_project

import content.entity.gfx.areaGfx
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectShape
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random

/**
 * Each player can have one barrier, which stops orbs of either colour.
 */
class GreatOrbProjectBarriers : Script {
    init {
        itemOption("Make-barrier", "yellow_barrier_generator,green_barrier_generator") {
            make()
        }

        objectOperate("Pass-through", "gop_barrier_yellow,gop_barrier_green") { (target) ->
            pass(target)
        }

        objectOperate("Destroy", "gop_barrier_yellow,gop_barrier_green") { (target) ->
            destroy(target)
        }
    }

    private fun Player.make() {
        val game: GreatOrbProjectGame? = get("gop_game")
        if (game == null || !game.inRound || !game.inTemple(tile) || GameObjects.getShape(tile, ObjectShape.CENTRE_PIECE_STRAIGHT) != null) {
            message("You cannot create a barrier here.")
            return
        }
        if (game.altarDistance(tile) <= 1) {
            message("You cannot create a barrier this close to the altar.") // https://youtu.be/Uaii7rWxnP4?t=263
            return
        }
        // Where players arrive is where the portal to the next altar opens https://runescape.wiki/w/The_Great_Orb_Project?oldid=4845590
        if (tile.distanceTo(game.current.tile("arrival")) <= 1) {
            message("You cannot create a barrier this close to the portal.") // TODO proper message
            return
        }
        if (hasClock("gop_barrier_delay")) {
            return
        }
        start("gop_barrier_delay", 7) // Guessed
        val team = get("gop_team", "")
        val barrier: GameObject? = get("gop_barrier")
        if (barrier != null && game.barriers.remove(barrier)) {
            GameObjects.remove(barrier)
        }
        anim("set_barrier")
        areaGfx("gop_barrier_set_$team", tile)
        val tile = tile
        queue("gop_barrier", 2) {
            if (get<GreatOrbProjectGame>("gop_game") != game || !game.inRound || GameObjects.getShape(tile, ObjectShape.CENTRE_PIECE_STRAIGHT) != null) {
                return@queue
            }
            val placed = GameObjects.add("gop_barrier_$team", tile)
            game.barriers.add(placed)
            set("gop_barrier", placed)
            GreatOrbProject.addActivity(this, ACTIVITY)
        }
    }

    private suspend fun Player.pass(barrier: GameObject) {
        if (!contains("gop_game")) {
            return
        }
        val destination = barrier.tile.add(barrier.tile.delta(tile))
        if (Collisions.check(destination, BLOCKED)) {
            message("You can't pass through the barrier from here.") // TODO proper message
            return
        }
        walkOverDelay(destination, forceWalk = false)
    }

    private fun Player.destroy(barrier: GameObject) {
        val game: GreatOrbProjectGame = get("gop_game") ?: return
        if (barrier !in game.barriers) {
            return
        }
        anim("remove_barrier")
        val colour = barrier.id.removePrefix("gop_barrier_")
        if (colour != get("gop_team", "") && random.nextInt(DESTROY_CHANCE) != 0) {
            message("You fail to remove the barrier.")
            return
        }
        message("You remove the barrier.")
        areaGfx("gop_barrier_remove_$colour", barrier.tile)
        game.barriers.remove(barrier)
        GameObjects.remove(barrier)
        // Objects are equal by value, so the owner would otherwise remove a later barrier built on the same tile
        for (player in game.players) {
            if (player.get<GameObject>("gop_barrier") == barrier) {
                player.clear("gop_barrier")
            }
        }
        GreatOrbProject.addActivity(this, ACTIVITY)
    }

    companion object {
        private const val ACTIVITY = 100
        private const val DESTROY_CHANCE = 4 // Guessed, 1 in 6 attempts succeeded in recordings
        private const val BLOCKED = CollisionFlag.FLOOR or CollisionFlag.FLOOR_DECORATION or CollisionFlag.OBJECT
    }
}

package content.minigame.gnomeball

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import kotlin.math.abs

/**
 * The green wingers take a pass, run alongside the player and pass it back
 */
class GnomeballWingers : Script {

    init {
        npcOperate("Pass-to", "gnome_winger") { (target) ->
            pass(target)
        }
    }

    private fun Player.pass(winger: NPC) {
        if (!Gnomeball.playing(this)) {
            return
        }
        if (winger["gnomeball_busy", false]) {
            message("The winger already has a ball.") // TODO proper message
            return
        }
        if (!Gnomeball.takeBall(this)) {
            message("You don't have the ball.") // TODO proper message
            return
        }
        set("gnomeball_passed", true)
        winger["gnomeball_busy"] = true
        winger.mode = EmptyMode
        winger.steps.clear()
        winger.face(this)
        Gnomeball.throwBall(this, winger)
        message("You throw the ball.")
        winger.anim("gnome_catch", delay = 53)
        run(winger, this)
    }

    private fun run(winger: NPC, player: Player) {
        val home: Tile = winger["spawn_tile", winger.tile]
        winger.queue("gnomeball_run") {
            delay(2)
            transform("gnome_winger_with_ball", collision = false)
            var ticks = 0
            // TODO unsure of the exact conditions before the winger passes back
            while (Gnomeball.playing(player) && ticks < MAX_RUN && (ticks < MIN_RUN || abs(tile.x - player.tile.x) > 1)) {
                walkTo(Tile(player.tile.x.coerceIn(MIN_X, MAX_X), home.y))
                delay(1)
                ticks++
            }
            if (Gnomeball.playing(player)) {
                passBack(this, player)
            }
            clearTransform()
            walkTo(home)
            set("gnomeball_busy", false)
        }
    }

    private fun passBack(winger: NPC, player: Player) {
        player.message("The gnome passes the ball back.")
        winger.steps.clear()
        winger.face(player)
        winger.anim("gnome_throw")
        winger.shoot("gnomeball_travel", player, delay = 34, flightTime = 26, height = 36, endHeight = 41, curve = 15)
        areaSound("gnomeball_throw", winger.tile)
        areaSound("gnomeball_catch", player.tile, delay = 27)
        player.queue("gnomeball_catch") {
            delay(1)
            if (Gnomeball.playing(player)) {
                anim("human_gnomeball_catch", delay = 27)
                Gnomeball.giveBall(player)
            }
        }
    }

    companion object {
        private const val MIN_RUN = 8
        private const val MAX_RUN = 20
        private const val MIN_X = 2386
        private const val MAX_X = 2401
    }
}

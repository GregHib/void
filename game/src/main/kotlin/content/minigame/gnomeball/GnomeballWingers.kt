package content.minigame.gnomeball

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.proj.shoot
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile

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
        if (!Gnomeball.hasBall(this)) {
            message(Gnomeball.NO_BALL)
            return
        }
        if (winger["gnomeball_busy", false]) {
            message("The winger already has a ball.") // TODO proper message
            return
        }
        if (!Gnomeball.takeBall(this)) {
            return
        }
        set("gnomeball_in_play", true)
        winger["gnomeball_busy"] = true
        winger.mode = EmptyMode
        winger.steps.clear()
        winger.face(this)
        val arrives = Gnomeball.throwBall(this, winger)
        message("You throw the ball.", ChatType.Filter)
        winger.anim("gnome_catch", delay = arrives)
        run(winger, this)
    }

    private fun run(winger: NPC, player: Player) {
        val home: Tile = winger["spawn_tile", winger.tile]
        winger.queue("gnomeball_run") {
            delay(2)
            transform("gnome_winger_with_ball", collision = false)
            var ticks = 0
            // The winger passes back once it has caught up with the player
            while (Gnomeball.playing(player) && ticks < MAX_RUN && (ticks < MIN_RUN || tile.x < player.tile.x)) {
                walkTo(Tile(player.tile.x.coerceIn(MIN_X, MAX_X), player.tile.y))
                delay(1)
                ticks++
            }
            if (Gnomeball.playing(player)) {
                passBack(this, player)
            }
            clearTransform()
            mode = Wander(this, home)
            set("gnomeball_busy", false)
        }
    }

    private fun passBack(winger: NPC, player: Player) {
        player.message("The gnome passes the ball back.")
        winger.steps.clear()
        winger.face(player)
        winger.anim("gnome_throw")
        val flight = 6 + 5 * winger.tile.distanceTo(player.tile)
        winger.shoot("gnomeball_travel", player, delay = 34, flightTime = flight, height = 36, endHeight = 41, curve = 15)
        val arrives = flight + 1
        areaSound("gnomeball_throw", winger.tile)
        areaSound("gnomeball_catch", player.tile, delay = arrives)
        player.anim("human_gnomeball_catch", delay = arrives)
        player.queue("gnomeball_catch") {
            delay(2)
            if (Gnomeball.playing(player)) {
                Gnomeball.giveBall(player)
            }
        }
    }

    companion object {
        private const val MIN_RUN = 2
        private const val MAX_RUN = 20
        private const val MIN_X = 2386
        private const val MAX_X = 2401
    }
}

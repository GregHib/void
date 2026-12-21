package content.minigame.stealing_creation

import content.entity.combat.underAttack
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import content.entity.world.music.MusicApi
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import content.minigame.stealing_creation.StealingCreation.Companion.plot
import content.minigame.stealing_creation.StealingCreation.Companion.plotType
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.appearance
import world.gregs.voidps.engine.entity.character.player.flagAppearance
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

/**
 * Obstacles and features placed around the arena: rifts and walls to cross, fog to hide in, altars to recharge at
 * and the mystics in each base.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Arena
 */
class StealingCreationArena :
    Script,
    MusicApi {

    init {
        // The arena is a copy of the region the track belongs to, so it's picked by hand whenever a song ends
        nextSong {
            if (controller(this) != null) "stealing_creation" else null
        }

        objectOperate("Jump", "stealing_creation_rift") { (target) ->
            arriveDelay()
            cross(target, Skill.Agility, RIFT_LEVEL, "wild_ditch_jump", delay = 60, startDelay = 33)
        }

        objectOperate("Climb", "stealing_creation_wall*") { (target) ->
            arriveDelay()
            cross(target, Skill.Agility, WALL_LEVEL, "stealing_creation_climb_wall")
        }

        objectOperate("Pray", "stealing_creation_altar") {
            if (controller(this) == null) {
                return@objectOperate
            }
            if (levels.get(Skill.Prayer) >= levels.getMax(Skill.Prayer) && levels.get(Skill.Summoning) >= levels.getMax(Skill.Summoning) && runEnergy >= MAX_RUN_ENERGY) {
                message("You already have full Prayer points.")
                return@objectOperate
            }
            arriveDelay()
            anim("altar_pray")
            levels.set(Skill.Prayer, levels.getMax(Skill.Prayer))
            levels.set(Skill.Summoning, levels.getMax(Skill.Summoning))
            runEnergy = MAX_RUN_ENERGY
            message("The power of creation itself washes through you, making you feel rejuvenated.")
        }

        moved {
            // The client keeps anyone building where they are until the animation ends, then hurries them along the whole route
            if (hasClock("stealing_creation_building")) {
                stop("stealing_creation_building")
                clearAnim()
            }
            val npc = controller(this) ?: return@moved
            val index = plot(npc, tile)
            val inFog = index != -1 && plotType(npc, index) == "fog" && fogged(tile)
            if (inFog != get("stealing_creation_fog", false)) {
                set("stealing_creation_fog", inFog)
                // Nothing can be summoned from hiding
                // The fog can only be walked through, and whoever leaves it is disoriented and walks for a moment longer
                if (inFog) {
                    set("no_summoning_message", "You can't summon a familiar while you are hidden.") // TODO proper message
                    start("walk_only", -1)
                    // Whoever was following loses sight of them
                    for (other in StealingCreation.players(npc, "blue") + StealingCreation.players(npc, "red")) {
                        if ((other.mode as? Follow)?.target == this) {
                            other.mode = EmptyMode
                        }
                    }
                } else {
                    clear("no_summoning_message")
                    start("walk_only", DISORIENTED_TICKS)
                    softTimers.start("stealing_creation_disoriented")
                }
                // Not just for where they go next, the rest of the way they were already going is walked too
                steps.update(noRun = true)
                softTimers.start("stealing_creation_fog")
            }
        }

        // The client is up to a tick behind the server, so players vanish and reappear once they are seen to cross the edge
        timerStart("stealing_creation_fog") { 1 }

        timerTick("stealing_creation_fog") {
            if (get("stealing_creation_fog", false)) {
                // A model-less npc, players are hidden from view inside the fog, and off everyone else's right-click menu
                appearance.hidden = true
                transform("rupert_the_beard_3")
            } else {
                appearance.hidden = false
                clearTransform()
            }
            flagAppearance()
            Timer.CANCEL
        }

        timerStart("stealing_creation_disoriented") { DISORIENTED_TICKS }

        timerTick("stealing_creation_disoriented") {
            if (!hasClock("walk_only")) {
                steps.update(noRun = false)
            }
            Timer.CANCEL
        }

        npcOperate("Talk-to", "stealing_creation_mystic*") {
            if (controller(this) == null) {
                return@npcOperate
            }
            // Recordings show life points and run energy restored in full
            if (levels.get(Skill.Constitution) < levels.getMax(Skill.Constitution)) {
                npc<Neutral>("You look hurt! Let me restore you.")
                levels.set(Skill.Constitution, levels.getMax(Skill.Constitution))
                runEnergy = MAX_RUN_ENERGY
            }
            choice {
                option("Show me the remaining clay.") {
                    StealingCreation.showClay(this)
                }
                option("I want to quit!") {
                    npc<Neutral>("If you leave the game early you will not score any points for that game, and you will be unable to join a new game for five minutes.")
                    choice {
                        option("Yes, I want to leave.") {
                            StealingCreation.leave(this, deserter = true)
                        }
                        option("No, I'll keep playing.")
                    }
                }
                option("Never mind.")
            }
        }

        npcOperate("Show-clay", "stealing_creation_mystic*") {
            StealingCreation.showClay(this)
        }
    }

    /**
     * Jumps or climbs across an obstacle from the side the player is on to the other side.
     * Obstacles are lines of locs, so they are crossed at right angles to the line whichever end the player came from.
     */
    private suspend fun Player.cross(target: GameObject, skill: Skill, level: Int, animation: String, delay: Int? = null, startDelay: Int = 0) {
        if (controller(this) == null || !has(skill, level, message = true)) {
            return
        }
        val type = target.id.removeSuffix("_2").removeSuffix("_3").removeSuffix("_4")
        // Locs can be bigger than a tile and are only found on their south-west tile
        val blocked = { tile: Tile ->
            (0 until target.width).any { dx ->
                (0 until target.height).any { dy ->
                    GameObjects.at(tile.add(-dx, -dy)).any { it.id.startsWith(type) && tile.x < it.tile.x + it.width && tile.y < it.tile.y + it.height }
                }
            }
        }
        val northSouth = blocked(target.tile.addY(target.height)) || blocked(target.tile.addY(-1))
        val side = when {
            northSouth -> if (tile.x <= target.tile.x) Direction.WEST else Direction.EAST
            else -> if (tile.y <= target.tile.y) Direction.SOUTH else Direction.NORTH
        }
        var start = target.tile
        while (blocked(start)) start = start.add(side)
        var destination = target.tile
        while (blocked(destination)) destination = destination.add(side.inverse())
        var arriving = visuals.moved
        if (tile != start) {
            arriving = true
            walkToDelay(start)
            if (tile != start) {
                return
            }
        }
        val direction = side.inverse()
        face(direction)
        if (arriving) {
            // The client is up to a tick behind the server and has to finish walking here first
            delay(2)
        } else if (underAttack && AnimationDefinitions.get(animation).priority < BLOCK_PRIORITY) {
            // The client won't swap a block animation for a lesser one, so the flinch from a hit is cleared a tick ahead
            clearAnim()
            delay(1)
        }
        anim(animation, override = true)
        exactMoveDelay(destination, delay ?: (start.distanceTo(destination) * 30), direction, startDelay)
    }

    /**
     * The fog covers part of its plot. Locs are only found on their south-west tile.
     */
    private fun fogged(tile: Tile): Boolean = (0 until FOG_SIZE).any { dx ->
        (0 until FOG_SIZE).any { dy ->
            GameObjects.at(tile.add(-dx, -dy)).any { it.id == "stealing_creation_fog" && tile.x < it.tile.x + it.width && tile.y < it.tile.y + it.height }
        }
    }

    companion object {
        private const val FOG_SIZE = 4

        // "Momentarily disoriented", three seconds as remembered; no source gives the length
        private const val DISORIENTED_TICKS = 5
        private const val RIFT_LEVEL = 40
        private const val WALL_LEVEL = 60

        // Priority of the animations players block hits with
        private const val BLOCK_PRIORITY = 6
    }
}

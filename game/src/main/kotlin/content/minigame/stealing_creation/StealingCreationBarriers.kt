package content.minigame.stealing_creation

import content.entity.combat.hit.Damage
import content.entity.effect.frozen
import content.minigame.stealing_creation.StealingCreation.Companion.PLOTS
import content.minigame.stealing_creation.StealingCreation.Companion.PLOT_SIZE
import content.minigame.stealing_creation.StealingCreation.Companion.controller
import content.minigame.stealing_creation.StealingCreation.Companion.players
import content.minigame.stealing_creation.StealingCreation.Companion.plot
import content.minigame.stealing_creation.StealingCreation.Companion.plotOwner
import content.minigame.stealing_creation.StealingCreation.Companion.plotTile
import content.minigame.stealing_creation.StealingCreation.Companion.plotType
import content.minigame.stealing_creation.StealingCreation.Companion.setPlotOwner
import content.minigame.stealing_creation.StealingCreation.Companion.team
import content.skill.melee.weapon.weapon
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Barriers built around a plot keep the other team out and become a safe spot and respawn point for the builders.
 * They lose health over time and when attacked, and can be repaired by their team.
 * https://runescape.wiki/w/Stealing_Creation?oldid=5087110#Barriers
 */
class StealingCreationBarriers : Script {

    init {
        objectOperate("Build", "stealing_creation_barrier_space*") { (target) ->
            build(target)
        }

        objectOperate("Repair", "stealing_creation_own_barrier*") { (target) ->
            repair(target)
        }

        // Attacked from the tile outside the wall, never from the wall's own tile where the attacker would stand in it
        objectApproach("Attack", "stealing_creation_enemy_barrier*") { (target) ->
            attack(target)
        }

        // Someone already standing against the wall has arrived, so is never approaching
        objectOperate("Attack", "stealing_creation_enemy_barrier*") { (target) ->
            attack(target)
        }

        objectOperate("Go-through", "stealing_creation_own_barrier_door*") { (target) ->
            walkOverDelay(front(this, target))
            passThrough(this, target)
            message("You pass the barrier.")
        }

        objectOperate("Pass-through", "stealing_creation_own_base_door*") { (target) ->
            walkOverDelay(front(this, target))
            passThrough(this, target)
            message("You pass through the barrier.")
        }
    }

    private suspend fun Player.build(target: GameObject) {
        val npc = controller(this) ?: return
        val team = team(this) ?: return
        val index = plot(npc, target.tile)
        if (index == -1 || plotOwner(npc, index) != "none") {
            return
        }
        if (StealingCreationTutorial.refuses(this, "wall:${plotType(npc, index)}")) {
            return
        }
        val tier = (5 downTo 1).firstOrNull { inventory.count("barrier_class_$it") >= BUILD_COST && has(Skill.Construction, level(it)) }
        if (tier == null) {
            message("You do not have enough barriers that you have the Construction level to use.")
            return
        }
        // Where the walls go and everything inside them, the same on every side
        val corner = plotTile(npc, index).add(1, 1)
        val enemy = if (team == "blue") "red" else "blue"
        if (players(npc, enemy).any { it.tile.x - corner.x in 0 until WALLED_SIZE && it.tile.y - corner.y in 0 until WALLED_SIZE }) {
            message("You cannot build a barrier with enemies so close!")
            return
        }
        arriveDelay()
        anim("stealing_creation_build_barrier")
        start("stealing_creation_held", BUILD_TICKS)
        delay(1)
        // Someone else may have built here in the meantime
        if (plotOwner(npc, index) != "none" || !inventory.remove("barrier_class_$tier", BUILD_COST)) {
            return
        }
        npc.get<IntArray>("stealing_creation_barrier_class")!![index] = tier
        npc.get<IntArray>("stealing_creation_barrier_hp")!![index] = tier * HP_PER_CLASS
        npc.get<IntArray>("stealing_creation_barrier_built")!![index] = npc["stealing_creation_ticks", 0]
        setPlotOwner(npc, index, team)
        place(npc, index)
    }

    private suspend fun Player.repair(target: GameObject) {
        val npc = controller(this) ?: return
        val index = plot(npc, target.tile)
        if (index == -1 || plotOwner(npc, index) != team(this)) {
            return
        }
        val tier = npc.get<IntArray>("stealing_creation_barrier_class")!![index]
        val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
        // Refused in a recorded game until the walls are seen to be damaged
        if (stage(hp[index], tier) == 0) {
            message("That barrier does not need repairing.")
            return
        }
        val plank = (tier..5).firstOrNull { inventory.contains("barrier_class_$it") && has(Skill.Construction, level(it)) }
        if (plank == null) {
            message("You need a barrier of class $tier or higher to repair this wall.")
            return
        }
        if (!inventory.remove("barrier_class_$plank")) {
            return
        }
        anim("stealing_creation_build_barrier")
        start("stealing_creation_held", BUILD_TICKS)
        hp[index] = (hp[index] + HP_PER_CLASS).coerceAtMost(tier * HP_PER_CLASS)
        update(npc, index)
    }

    /**
     * Waiting on a walk that a freeze has stopped would hold every hit on them back to land at once
     */
    private suspend fun Player.walkUnlessFrozen(to: Tile) {
        if (frozen) {
            return
        }
        walkTo(to)
        var ticks = 0
        while (tile != to && !frozen && ticks++ < 50 && mode != EmptyMode) {
            delay()
        }
    }

    private suspend fun Player.attack(target: GameObject) {
        val npc = controller(this) ?: return
        val index = plot(npc, target.tile)
        val team = team(this) ?: return
        if (index == -1 || plotOwner(npc, index) == "none" || plotOwner(npc, index) == team) {
            return
        }
        // The click's own path runs on to the wall's tile
        steps.clear()
        val stand = attackTile(this, plotTile(npc, index), target)
        val hidden = get("stealing_creation_fog", false)
        walkUnlessFrozen(stand)
        // Stepping into fog stops them for good
        if (!hidden && get("stealing_creation_fog", false)) {
            return
        }
        // With the plot next door in the way there's only the wall's own tile to stand on
        if (tile != stand) {
            walkUnlessFrozen(target.tile)
        }
        if (tile != stand && tile != target.tile) {
            steps.clear()
            message(if (frozen) "A magical force stops you from moving." else "I can't reach that.")
            return
        }
        arriveDelay()
        val from = tile
        // It can crumble or be rebuilt by their own team at any time, a repair doesn't stop anyone
        while (tile == from && controller(this) == npc && plotOwner(npc, index) != "none" && plotOwner(npc, index) != team) {
            // Timed by a clock so clicking again is no faster, and paused so they can walk off and hits on them don't queue up
            val wait = remaining("stealing_creation_barrier_attack")
            if (wait > 0) {
                pause(wait)
                continue
            }
            start("stealing_creation_barrier_attack", ATTACK_DELAY)
            face(target)
            // Kicked in every recorded attack, even by someone wielding a butterfly net
            anim("unarmed_kick")
            val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!!
            hp[index] = hp[index] - random.nextInt(Damage.maximum(this, this, "crush", weapon) / 10 + 1).coerceAtLeast(1)
            if (hp[index] <= 0) {
                remove(npc, index)
                return
            }
            update(npc, index)
        }
    }

    /**
     * Moves through a team-only doorway, a wall on the outward edge of its tile, to the other side
     */
    private fun outward(door: GameObject) = when (door.rotation) {
        0 -> Direction.WEST
        1 -> Direction.NORTH
        2 -> Direction.EAST
        else -> Direction.SOUTH
    }

    /**
     * The tile squarely in front of [door] on [player]'s side of it, doors are stepped through straight and never at an angle
     */
    private fun front(player: Player, door: GameObject): Tile {
        val outward = outward(door)
        val delta = player.tile.delta(door.tile)
        val outside = delta.x * outward.delta.x + delta.y * outward.delta.y > 0
        return if (outside) door.tile.add(outward) else door.tile
    }

    private fun passThrough(player: Player, door: GameObject) {
        val outward = outward(door)
        val outside = door.tile.add(outward)
        val destination = if (player.tile == outside) door.tile else outside
        val team = team(player) ?: return
        player.anim("pass_through_barrier")
        player.gfx("stealing_creation_pass_$team")
        player.exactMove(destination, 30 * player.tile.distanceTo(destination), if (destination == outside) outward else outward.inverse())
    }

    companion object {
        private const val BUILD_COST = 4
        private const val WALLED_SIZE = 6

        // How long the building animation runs
        private const val BUILD_TICKS = 5

        /**
         * Health of a class 1 barrier in a recorded game, where attackers took anywhere from 1 to 35 off it with a swing.
         * That higher classes have proportionally more is a guess, the mystics only say they last longer
         */
        const val HP_PER_CLASS = 250

        // Counted from when each barrier was built, a class 1 barrier left alone lasts a minute
        private const val DECAY_TICKS = 4
        private const val DECAY = 10
        private const val ATTACK_DELAY = 4
        private const val STAGES = 4

        private fun level(tier: Int) = (tier - 1) * 20

        /**
         * Every barrier slowly crumbles, falling apart completely when it runs out of health
         */
        fun decay(npc: NPC) {
            val hp = npc.get<IntArray>("stealing_creation_barrier_hp") ?: return
            val built = npc.get<IntArray>("stealing_creation_barrier_built") ?: return
            val ticks = npc["stealing_creation_ticks", 0]
            for (index in 0 until PLOTS) {
                if (hp[index] <= 0 || ticks == built[index] || (ticks - built[index]) % DECAY_TICKS != 0) {
                    continue
                }
                hp[index] -= DECAY
                if (hp[index] <= 0) {
                    remove(npc, index)
                } else {
                    update(npc, index)
                }
            }
        }

        /**
         * Where [player] stands to attack [wall]: a step out from the ring of walls, or a step in for someone caught inside.
         * A corner is attacked square on from whichever of its two faces is nearer, never diagonally, so those inside can still get out
         */
        private fun attackTile(player: Player, origin: Tile, wall: GameObject): Tile {
            val last = PLOT_SIZE - 2
            val x = wall.tile.x - origin.x
            val y = wall.tile.y - origin.y
            val dx = when (x) {
                1 -> -1
                last -> 1
                else -> 0
            }
            val dy = when (y) {
                1 -> -1
                last -> 1
                else -> 0
            }
            val inside = player.tile.x - origin.x in 2 until last && player.tile.y - origin.y in 2 until last
            val sign = if (inside) -1 else 1
            if (dx == 0 || dy == 0) {
                return wall.tile.add(dx * sign, dy * sign)
            }
            val across = wall.tile.add(dx * sign, 0)
            val along = wall.tile.add(0, dy * sign)
            return if (player.tile.distanceTo(along) < player.tile.distanceTo(across)) along else across
        }

        private fun remove(npc: NPC, index: Int) {
            npc.get<IntArray>("stealing_creation_barrier_hp")!![index] = 0
            npc.get<IntArray>("stealing_creation_barrier_class")!![index] = 0
            setPlotOwner(npc, index, "none")
            replace(npc, index) { obj ->
                when {
                    !obj.id.startsWith("stealing_creation_barrier_class_") -> null
                    obj.id.endsWith("gate_left") -> "stealing_creation_barrier_space_gate_left"
                    obj.id.endsWith("gate_right") -> "stealing_creation_barrier_space_gate_right"
                    else -> "stealing_creation_barrier_space"
                }
            }
        }

        private fun place(npc: NPC, index: Int) {
            val team = plotOwner(npc, index)
            val tier = npc.get<IntArray>("stealing_creation_barrier_class")!![index]
            replace(npc, index) { obj ->
                when (obj.id) {
                    "stealing_creation_barrier_space" -> "stealing_creation_barrier_class_${tier}_${team}_0"
                    "stealing_creation_barrier_space_gate_left" -> "stealing_creation_barrier_class_${tier}_${team}_gate_left"
                    "stealing_creation_barrier_space_gate_right" -> "stealing_creation_barrier_class_${tier}_${team}_gate_right"
                    else -> null
                }
            }
        }

        /**
         * How damaged walls with [hp] left look: whole above three quarters of their health and a stage worse at each quarter below
         */
        private fun stage(hp: Int, tier: Int): Int = STAGES - 1 - ((hp - 1) * STAGES / (tier * HP_PER_CLASS)).coerceIn(0, STAGES - 1)

        /**
         * Shows how damaged the barrier walls are
         */
        private fun update(npc: NPC, index: Int) {
            val team = plotOwner(npc, index)
            val tier = npc.get<IntArray>("stealing_creation_barrier_class")!![index]
            val hp = npc.get<IntArray>("stealing_creation_barrier_hp")!![index]
            val id = "stealing_creation_barrier_class_${tier}_${team}_${stage(hp, tier)}"
            replace(npc, index) { obj ->
                if (obj.id.startsWith("stealing_creation_barrier_class_") && !obj.id.contains("gate") && obj.id != id) id else null
            }
        }

        private fun replace(npc: NPC, index: Int, block: (GameObject) -> String?) {
            val origin = plotTile(npc, index)
            for (x in 0 until PLOT_SIZE) {
                for (y in 0 until PLOT_SIZE) {
                    val tile = Tile(origin.x + x, origin.y + y, origin.level)
                    for (obj in GameObjects.at(tile)) {
                        val replacement = block(obj) ?: continue
                        GameObjects.replace(obj, replacement)
                    }
                }
            }
        }
    }
}

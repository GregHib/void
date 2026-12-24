package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import org.rsmod.game.pathfinder.LineValidator
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.CLIENT_TICKS
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Blink
 * Blink runs across the room until a raised pillar stops him, then fights for a number of attacks before fleeing again
 */
class Blink(val lineValidator: LineValidator) : Script {
    init {
        npcSpawn("rand_blink_*") {
            cycle()
        }

        // Before the first run, or while there are attacks left before he flees
        npcCondition("blink_ready") {
            val phase = get("blink_phase", 0)
            phase == 0 || phase >= FINAL_PHASE || get("blink_attacks", 0) < phase
        }

        npcCondition("blink_final") { get("blink_phase", 0) >= FINAL_PHASE }

        npcAttack("blink", "stab") { countAttack(this) }

        npcAttack("blink", "range") { countAttack(this) }

        npcAttack("blink", "magic") { countAttack(this) }

        npcAttack("blink", "knives") { knives(this) }

        canAttack("rand_blink_*") { target -> target.transformId != "rand_blink_innactive" }

        objectOperate("Raise", "blink_pillar_sunken_*") { (target) ->
            val room = dungeonRoomBounds()
            val boss = blink()
            if (boss != null && target.tile == boss.dungeonRoomTile(3, 12)) {
                message("This pillar seems to be broken, and will not rise.")
                return@objectOperate
            }
            if (room.any { raised(it) }) {
                message("The mechanism will not respond while the other pillar is raised.")
                return@objectOperate
            }
            if (dungeonRoomPlayers().any { it.tile == target.tile } || (boss != null && !boss.hide && boss.tile == target.tile)) {
                message("Something is in the way of the pillar.") // TODO proper message
                return@objectOperate
            }
            // TODO sound
            target.replace(target.id.replace("blink_pillar_sunken_", "pillar_"), ticks = PILLAR_TICKS)
        }
    }

    private fun NPC.cycle() {
        queue("blink", 1) {
            if (dead) {
                return@queue
            }
            if (transformId == "rand_blink_innactive") {
                sprint(this)
            } else {
                fight(this)
            }
            cycle()
        }
    }

    private fun Player.blink(): NPC? {
        for (zone in dungeonRoomBounds().toZones(tile.level)) {
            return NPCs.at(zone).firstOrNull { it.id.startsWith("rand_blink_") && !it.dead } ?: continue
        }
        return null
    }

    private fun raised(tile: Tile) = GameObjects.findOrNull(tile, "pillar_63") != null ||
        GameObjects.findOrNull(tile, "pillar_64") != null ||
        GameObjects.findOrNull(tile, "pillar_65") != null

    private fun fight(boss: NPC) {
        val phase = boss["blink_phase", 0]
        if (phase == 0) {
            if (boss.dungeonRoomPlayers().isNotEmpty()) {
                flee(boss)
            }
            return
        }
        if (phase >= FINAL_PHASE) {
            return
        }
        val attacked = boss["blink_attacks", 0] >= phase && !boss.hasClock("blink_last_attack")
        if (attacked || boss.levels.get(Skill.Constitution) <= threshold(boss, phase)) {
            flee(boss)
        }
    }

    /**
     * Flees after being hit down to 90%, 70% and 40% of his life points
     */
    private fun threshold(boss: NPC, phase: Int): Int {
        val percent = when (phase) {
            1 -> 90
            2 -> 70
            3 -> 40
            else -> 100
        }
        return boss.levels.getMax(Skill.Constitution) * percent / 100
    }

    private fun countAttack(boss: NPC) {
        if (boss.inc("blink_attacks") >= boss["blink_phase", 0]) {
            boss.start("blink_last_attack", 2)
        }
    }

    private fun flee(boss: NPC) {
        // When he runs out of attacks before taking enough damage his health still drops to the threshold
        val threshold = threshold(boss, boss["blink_phase", 0])
        if (boss.levels.get(Skill.Constitution) > threshold) {
            boss.levels.set(Skill.Constitution, threshold)
        }
        boss.transform("rand_blink_innactive", collision = false)
        boss.mode = EmptyMode
        boss.huntMode = ""
        boss.say(if (random.nextBoolean()) "Over here!" else "C...Can't catch me!")
        boss.anim("blink_portal_down")
        boss.gfx("blink_portal_down")
        boss["blink_running"] = false
        boss["blink_tick"] = LEAVE_TICK
    }

    private fun sprint(boss: NPC) {
        if (boss["blink_stunned", false]) {
            recover(boss)
            return
        }
        val tick = boss.inc("blink_tick")
        when {
            tick >= RUN_CYCLE -> portal(boss)
            boss["blink_running", false] -> step(boss, tick)
            tick >= HIDE_TICK -> boss.hide = true
        }
    }

    /**
     * Appear from a random wall portal, lined up with a row of pillars
     */
    private fun portal(boss: NPC) {
        if (boss.dungeonRoomPlayers().isEmpty()) {
            return
        }
        val lane = lanes.random(random)
        val eastwards = random.nextBoolean()
        val start = if (eastwards) boss.dungeonRoomTile(2, lane) else boss.dungeonRoomTile(lane, 13)
        val end = if (eastwards) boss.dungeonRoomTile(12, lane) else boss.dungeonRoomTile(lane, 3)
        boss.mode = EmptyMode
        boss.steps.clear()
        boss.tele(start)
        boss.hide = false
        boss.running = true
        boss["blink_end"] = end
        boss["blink_running"] = true
        boss["blink_tick"] = 0
        // TODO portal gfx, the recorded one (8817) isn't in the cache
    }

    private fun step(boss: NPC, tick: Int) {
        val end: Tile = boss["blink_end"] ?: return
        if (boss.tile == end) {
            boss["blink_running"] = false
            boss.hide = true
            return
        }
        val direction = end.delta(boss.tile).toDirection()
        val next = boss.tile.add(direction)
        if (raised(next)) {
            collide(boss)
            return
        }
        // Stop short of a pillar two tiles away, the collision happens next tick
        boss.walkTo(if (raised(next.add(direction))) next else end, noCollision = true)
        if (tick == SHOUT_TICK) {
            cloud(boss)
        }
    }

    /**
     * A shout and a burst of steam which hits anyone near who isn't hiding behind a pillar
     */
    private fun cloud(boss: NPC) {
        boss.say(lines.random(random))
        boss.anim("blink_cloud")
        boss.gfx("blink_cloud_cast")
        // TODO shout sounds
        for (player in boss.dungeonRoomPlayers()) {
            if (player.tile.distanceTo(boss.tile) > CLOUD_RADIUS || !lineValidator.hasLineOfSight(boss, player)) {
                continue
            }
            player.gfx("blink_cloud_hit")
            player.damage(random.nextInt(0..Damage.npcMaximum(boss, "range", 0)), delay = 1, type = "range", source = boss) // Guess
        }
    }

    private fun collide(boss: NPC) {
        boss.steps.clear()
        boss.mode = EmptyMode
        boss.say("Oof!")
        boss.anim("blink_walk_fall")
        boss["blink_running"] = false
        boss["blink_stunned"] = true
    }

    private fun recover(boss: NPC) {
        boss.clear("blink_stunned")
        boss.clearTransform()
        boss.running = false
        boss.huntMode = null
        boss.inc("blink_phase")
        boss["blink_attacks"] = 0
        boss.start("action_delay", 3)
        val target = boss.dungeonRoomPlayers().minByOrNull { it.tile.distanceTo(boss.tile) } ?: return
        boss.interactPlayer(target, "Attack")
    }

    /**
     * A knife thrown into a portal comes out of the others, hitting everyone several times
     */
    private fun knives(boss: NPC) {
        val time = boss.shoot("blink_dagger_travel", boss.dungeonRoomTile(13, lanes.random(random)))
        boss.queue("blink_knives", CLIENT_TICKS.toTicks(time)) {
            for (player in boss.dungeonRoomPlayers()) {
                repeat(KNIVES) {
                    knife(boss, player)
                }
            }
        }
    }

    private fun knife(boss: NPC, player: Player) {
        val lane = lanes.random(random)
        val source = when (random.nextInt(3)) {
            0 -> boss.dungeonRoomTile(2, lane)
            1 -> boss.dungeonRoomTile(13, lane)
            else -> boss.dungeonRoomTile(lane, 13)
        }
        val time = source.shoot("blink_dagger_travel", player.tile, height = 8, endHeight = 7)
        val damage = random.nextInt(0..Damage.npcMaximum(boss, "range", 0) / 2) // Guess
        player.damage(damage, delay = CLIENT_TICKS.toTicks(time), type = "range", source = boss)
    }

    private val lanes = listOf(3, 6, 9, 12)

    private val lines = listOf(
        "Ah! Grrrr...",
        "Aha! Huh? Ahaha!",
        "C...Can't catch me!",
        "Aaahaahaha!",
        "A face! A huuuge face!",
        "...he saw me!",
        "Over here!",
        "Where...who?",
        "Grrrr...",
        "Bli...Bli..",
        "More t...tea Alice?",
        "And a nice c...chianti!",
        "Coo-coo-ca-choo!",
        "A whole new world!",
        "There's no place like home.",
        "See you all next year!",
        "The Spire...doors...archways...",
    )

    companion object {
        private const val FINAL_PHASE = 4
        private const val PILLAR_TICKS = 7

        // Ticks from appearing: running, a shout after passing the third pillar, then hidden until the next portal
        private const val SHOUT_TICK = 3
        private const val LEAVE_TICK = 4
        private const val HIDE_TICK = 6
        private const val RUN_CYCLE = 10
        private const val CLOUD_RADIUS = 4
        private const val KNIVES = 3 // Guess

        /**
         * Blink can't be hurt while he is running
         */
        fun damage(boss: NPC, damage: Int): Int = if (boss.transformId == "rand_blink_innactive") 0 else damage
    }
}

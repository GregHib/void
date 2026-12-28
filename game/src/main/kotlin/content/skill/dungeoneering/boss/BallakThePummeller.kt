package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import content.skill.prayer.PrayerApi
import content.skill.prayer.getActivePrayerVarKey
import content.skill.prayer.isCurses
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.remove
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Bal'lak_the_Pummeller
 */
class BallakThePummeller :
    Script,
    PrayerApi {
    init {
        npcCombatPrepare("rand_war_demon_*") {
            if (!contains("ballak_fighting")) {
                set("ballak_fighting", true)
                // Both were first used ~20 ticks into the fight
                start("ballak_whirlwind_cooldown", 20)
                start("ballak_ground_strike_cooldown", 20)
                rage()
            }
            true
        }

        npcCondition("ballak_whirlwind_ready") { !hasClock("ballak_whirlwind_cooldown") }

        npcCondition("ballak_ground_strike_ready") { !hasClock("ballak_ground_strike_cooldown") }

        npcAttack("ballak_the_pummeller", "whirlwind") {
            start("ballak_whirlwind_cooldown", 30) // Guess
            whirlwind()
        }

        npcAttack("ballak_the_pummeller", "ground_strike") {
            start("ballak_ground_strike_cooldown", 40) // Guess
            split()
        }

        npcDeath("rand_war_demon_*") {
            // TODO death gfx, the recorded one (3786) isn't in the cache
            closeRifts()
        }

        npcDespawn("rand_war_demon_*") {
            closeRifts()
        }

        prayerStart { prayer ->
            if (hasClock("ballak_injury") && (prayer.startsWith("protect_from") || prayer.startsWith("deflect_"))) {
                message("You've been injured and can't use protection prayers!")
                removeVarbit(getActivePrayerVarKey(), prayer)
            }
        }
    }

    /**
     * Hits everyone in melee range twice and knocks off their protection prayers
     */
    private fun NPC.whirlwind() {
        val max = Damage.npcMaximum(this, "crush", 0)
        for (player in dungeonRoomPlayers()) {
            if (player.tile.distanceTo(tile, size, size) > 1) {
                continue
            }
            repeat(2) {
                player.damage(random.nextInt(0..max), source = this)
            }
            val key = player.getActivePrayerVarKey()
            for (prayer in if (player.isCurses()) curses else prayers) {
                player.removeVarbit(key, prayer)
            }
            player.start("ballak_injury", 10) // Guess
            player.message("You've been injured and can't use protection prayers!")
        }
    }

    private fun NPC.split() {
        val bounds = tile.toCuboid(size, size)
        val tiles = (2..13)
            .flatMap { x -> (2..13).map { y -> dungeonRoomTile(x, y) } }
            .filter { it !in bounds && !Collisions.check(it, CollisionFlag.FLOOR or CollisionFlag.OBJECT) }
            .shuffled(random)
            .take(3)
        for (rift in tiles) {
            GameObjects.add("rand_war_demon_portal", rift)
        }
        set("ballak_rifts", get<List<Int>>("ballak_rifts", emptyList()) + tiles.map { it.id })
    }

    private fun NPC.rage() {
        queue("ballak_rage", 2) {
            tick()
        }
    }

    /**
     * Defence rises for as long as there are players in the room, rifts wear it back down
     */
    private fun NPC.tick() {
        if (dead) {
            return
        }
        val players = dungeonRoomPlayers()
        if (players.isEmpty()) {
            closeRifts()
            levels.clear(Skill.Defence)
            stop("ballak_whirlwind_cooldown")
            stop("ballak_ground_strike_cooldown")
            clear("ballak_fighting")
            return
        }
        val max = levels.getMax(Skill.Defence)
        val step = (max / 20).coerceAtLeast(1)
        // Guess, +5% every 6 ticks up to double
        if (inc("ballak_rage_ticks") % 3 == 0) {
            levels.boost(Skill.Defence, step, stack = true, maximum = max)
        }
        val rifts = get<List<Int>>("ballak_rifts", emptyList()).map { Tile(it) }
        val bounds = tile.toCuboid(size, size)
        if (rifts.any { it in bounds }) {
            if (!contains("ballak_weakened")) {
                set("ballak_weakened", true)
                for (player in players) {
                    player.message("The demon appears to weaken from standing over the portal.")
                }
            }
            if (levels.get(Skill.Defence) > max / 2) {
                levels.drain(Skill.Defence, step * 2) // Guess
            }
        } else {
            clear("ballak_weakened")
        }
        for (player in players) {
            if (rifts.none { player.tile.distanceTo(it) <= 1 }) {
                continue
            }
            // Guess
            player.levels.drain(Skill.Defence, 1)
            player.levels.drain(Skill.Prayer, 1)
            player.damage(random.nextInt(0..Damage.npcMaximum(this, "magic", 0) / 10), source = this)
        }
        rage()
    }

    private fun NPC.closeRifts() {
        for (rift in get<List<Int>>("ballak_rifts", emptyList())) {
            GameObjects.findOrNull(Tile(rift), "rand_war_demon_portal")?.remove()
        }
        clear("ballak_rifts")
    }

    private val prayers = listOf("protect_from_summoning", "protect_from_magic", "protect_from_missiles", "protect_from_melee")

    private val curses = listOf("deflect_summoning", "deflect_magic", "deflect_missiles", "deflect_melee")
}

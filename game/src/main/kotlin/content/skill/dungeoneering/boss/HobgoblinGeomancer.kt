package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.entity.effect.freeze
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import content.skill.prayer.PrayerApi
import content.skill.prayer.getActivePrayerVarKey
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.combat.CombatDamage
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.CLIENT_TICKS
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Hobgoblin_Geomancer
 */
class HobgoblinGeomancer :
    Script,
    PrayerApi {
    init {
        npcCondition("hobgoblin_geomancer_unbound") { target -> !target.frozen && !target.frozenImmune }

        npcAttack("hobgoblin_geomancer", "earth_blast") { target ->
            shoot("earth_blast", target, delay = 54, flightTime = 20 + 12 * distance(target), height = 37, endHeight = 31, curve = 0)
        }

        npcAttack("hobgoblin_geomancer", "prayer_sap", handler = ::sap)

        npcAttack("hobgoblin_geomancer", "weaken", handler = ::weaken)

        npcAttack("hobgoblin_geomancer", "entangle", handler = ::entangle)

        npcCombatDamage("rand_hobgoblin_shaman_*", handler = ::evade)

        prayerStart { prayer ->
            if (hasClock("geomancer_prayer_block")) {
                message("Your prayers have been disabled.")
                removeVarbit(getActivePrayerVarKey(), prayer)
            }
        }
    }

    private fun sap(boss: NPC, target: Character) {
        val time = boss.shoot("geomancer_prayer_sap_travel", target, flightTime = 20 + 10 * boss.distance(target))
        if (Damage.roll(boss, target, "magic") == -1) {
            boss.gfx("geomancer_prayer_sap_cast")
            target.gfx("spell_splash", delay = time)
            return
        }
        boss.gfx("geomancer_prayer_sap_hit")
        target.gfx("geomancer_prayer_sap_hit")
        boss.directHit((boss.levels.getMax(Skill.Constitution) / 400).coerceAtLeast(10), "healed") // Guess
        if (target !is Player) {
            return
        }
        boss.queue("geomancer_prayer_sap", CLIENT_TICKS.toTicks(time)) {
            disablePrayers(boss, target)
        }
    }

    private fun disablePrayers(boss: NPC, player: Player) {
        val key = player.getActivePrayerVarKey()
        if (player.get<List<Any>>(key).isNullOrEmpty()) {
            return
        }
        player.clear(key)
        player["using_quick_prayers"] = false
        player.start("geomancer_prayer_block", 25) // 15 seconds
        player.levels.drain(Skill.Prayer, 10) // Guess
        player.damage(random.nextInt(0..Damage.npcMaximum(boss, "magic", 0) / 8), source = boss) // Guess
        player.message("Your prayers have been disabled.")
    }

    private fun weaken(boss: NPC, target: Character) {
        val time = boss.shoot("weaken", target, delay = 41, flightTime = 20 + 10 * boss.distance(target), height = 37, endHeight = 31)
        if (Damage.roll(boss, target, "magic") == -1) {
            return
        }
        boss.queue("geomancer_weaken", CLIENT_TICKS.toTicks(time)) {
            target.levels.drain(Skill.Strength, multiplier = 0.05)
        }
    }

    private fun entangle(boss: NPC, target: Character) {
        val time = boss.shoot("bind", target, delay = 75, flightTime = 20, height = 37, endHeight = 0)
        if (Damage.roll(boss, target, "magic") == -1) {
            target.gfx("spell_splash", delay = time)
            return
        }
        target.gfx("entangle_impact", delay = time)
        target.freeze(20, force = true) // 12 seconds
        (target as? Player)?.message("A magical force stops you from moving.")
        target.damage(random.nextInt(0..Damage.npcMaximum(boss, "magic", 0) / 10), delay = 1, source = boss) // Guess
        // Only teleports away when the entangle lands
        boss.queue("geomancer_retreat", 2) {
            boss.teleport(boss.farTile(target.tile) ?: return@queue, target)
        }
    }

    /**
     * Teleports away from melee attackers and next to those keeping their distance
     */
    private fun evade(boss: NPC, hit: CombatDamage) {
        val player = hit.source as? Player ?: return
        if (boss.dead || boss.hasClock("geomancer_teleport")) {
            return
        }
        val tile = when (hit.type) {
            "range", "magic" -> {
                if (boss.distance(player) == 0 || random.nextInt(8) != 0) { // Guess
                    return
                }
                Direction.cardinal.map { player.tile.add(it) }.filter { it.open() }.randomOrNull(random)
            }
            "stab", "slash", "crush" -> {
                if (random.nextInt(16) != 0) { // Guess
                    return
                }
                boss.farTile(player.tile)
            }
            else -> return
        } ?: return
        boss.teleport(tile, player)
    }

    private fun NPC.teleport(destination: Tile, target: Character) {
        if (dead) {
            return
        }
        start("geomancer_teleport", 10) // Guess
        start("action_delay", 5)
        start("movement_delay", 3)
        anim("hobgoblin_geomancer_teleport")
        gfx("teleport_modern")
        queue("geomancer_teleport", 3) {
            tele(destination, clearMode = false)
            clearAnim()
            gfx("teleport_land_modern")
            if (target is Player && target in dungeonRoomPlayers()) {
                interactPlayer(target, "Attack")
            }
        }
    }

    private fun NPC.farTile(from: Tile): Tile? = (2..13)
        .flatMap { x -> (2..13).map { y -> dungeonRoomTile(x, y) } }
        .filter { it.distanceTo(from) >= 4 && it.open() }
        .randomOrNull(random)

    /**
     * Number of tiles between the boss and [target], projectiles take longer the further they travel
     */
    private fun NPC.distance(target: Character) = (tile.distanceTo(target.tile) - 1).coerceAtLeast(0)

    private fun Tile.open() = !Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)
}

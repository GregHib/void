package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.combat.hit.hit
import content.entity.gfx.areaGfx
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import content.skill.dungeoneering.dungeonRoomTile
import content.skill.prayer.protectRange
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.CLIENT_TICKS
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Shadow-Forger_Ihlakhizan
 */
class ShadowForgerIhlakhizan : Script {
    init {
        npcSpawn("rand_shadow_forger_*") {
            // Hangs above the chasm and never moves
            start("movement_delay", Int.MAX_VALUE)
        }

        npcAttack("shadow_forger_ihlakhizan", "melee", handler = ::spin)

        npcAttack("shadow_forger_ihlakhizan", "tears", handler = ::tears)

        npcAttack("shadow_forger_ihlakhizan", "beam") { target ->
            // Protection prayers don't work as the beam is typeless
            target.damage(random.nextInt(0..Damage.npcMaximum(this, "magic", 0)), delay = 3, source = this)
        }

        // TODO light burst special; deals heavy damage and drains 33% of combat levels unless behind a pillar (not recorded)

        npcDeath("rand_shadow_forger_*") {
            die()
        }
    }

    /**
     * The spin hits everyone next to the boss not just the target
     */
    private fun spin(boss: NPC, target: Character) {
        for (player in boss.dungeonRoomPlayers()) {
            if (player != target && player.tile.distanceTo(boss.tile, boss.size, boss.size) <= 1) {
                boss.hit(player, offensiveType = "crush", damage = Damage.roll(boss, player, "crush", range = 0..0))
            }
        }
    }

    private fun tears(boss: NPC, target: Character) {
        val area = boss.dungeonRoomBounds()
        val bounds = boss.tile.toCuboid(boss.size, boss.size)
        val tiles = mutableSetOf(target.tile)
        for (tile in area.toList().shuffled(random)) {
            if (tiles.size == 6) {
                break
            }
            if (tile !in bounds && !tile.solid()) {
                tiles.add(tile)
            }
        }
        val centre = boss.tile.add(boss.size / 2, boss.size / 2)
        for (tile in tiles) {
            val flight = 18 * tile.distanceTo(boss.tile, boss.size, boss.size)
            val time = centre.shoot("ihlakhizan_tear_travel", tile, flightTime = flight)
            boss.queue("ihlakhizan_tear", CLIENT_TICKS.toTicks(time)) {
                land(boss, tile)
            }
        }
    }

    private fun land(boss: NPC, tile: Tile) {
        areaGfx("ihlakhizan_tear_impact", tile)
        val splashes = Direction.all.map { tile.add(it) }.filter { !it.solid() }.shuffled(random).take(random.nextInt(2, 4))
        for (splash in splashes) {
            tile.shoot("ihlakhizan_tear_splash_travel", splash, flightTime = 20)
            areaGfx("ihlakhizan_tear_splash_impact", splash, delay = 20)
        }
        for (player in boss.dungeonRoomPlayers()) {
            if (player.tile != tile && player.tile !in splashes) {
                continue
            }
            var damage = Damage.roll(boss, player, "range", range = 0..0, skipAccuracyRoll = true)
            if (player.protectRange()) {
                damage /= 2 // Guess, only partly blocks the damage
            }
            player.damage(damage, delay = 1, type = "range", source = boss)
            if (damage > 0) {
                player.levels.drain(Skill.Defence, 1) // Guess
            }
        }
    }

    private fun NPC.die() {
        // The animation loops so can't be used as the combat definitions "death_anim"
        anim("ihlakhizan_death")
        val body = GameObjects.add("ihlakhizan_dead", tile)
        World.queue("ihlakhizan_dead_${tile.id}_${GameLoop.tick}", 10) {
            if (GameObjects.contains(body)) {
                body.replace("ihlakhizan_dead_loop")
            }
        }
        for ((x, y) in listOf(5 to 5, 5 to 10, 10 to 5, 10 to 10)) {
            val pillar = GameObjects.findOrNull(dungeonRoomTile(x, y), "pillar_105") ?: continue
            pillar.replace("pillar_106")
        }
    }

    private fun Tile.solid() = Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)
}

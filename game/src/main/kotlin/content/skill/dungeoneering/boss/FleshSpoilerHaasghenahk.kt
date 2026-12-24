package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.move.running
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Flesh-spoiler_Haasghenahk
 */
class FleshSpoilerHaasghenahk : Script {
    init {
        npcCondition("flesh_spoiler_mobile") { id.startsWith("rand_oclt_eyesplosion_mobile_") }

        npcSpawn("rand_oclt_eyesplosion_mobile_*") {
            spoil()
            stomp()
        }

        // The mobile body doesn't die, it bursts open and leaves its core behind
        npcCanDie("rand_oclt_eyesplosion_mobile_*") {
            if (!dead) {
                burst()
            }
            false
        }

        npcSpawn("rand_oclt_eyesplosion_static_*") {
            // The core never moves or attacks, apart from the eye attack
            start("movement_delay", Int.MAX_VALUE)
            anim("flesh_core_birth")
            gfx("flesh_core_birth")
            releaseSpawns()
            eye()
        }

        npcDeath("rand_oclt_eyesplosion_static_*") {
            killSpawns()
        }

        npcDeath("rand_oclt_eyesplosion_add_*") {
            it.dropItems = false
            it.respawn = false
        }
    }

    private fun NPC.burst() {
        dead = true
        mode = PauseMode
        steps.clear()
        anim("flesh_burst")
        // TODO sounds
        queue("flesh_burst", 5) {
            val core = NPCs.add(id.replace("mobile", "static"), tile.add(1, 1))
            core["in_multi_combat"] = true
            NPCs.remove(this)
        }
    }

    /**
     * Hard typeless damage every 15 seconds
     */
    private fun NPC.spoil() {
        queue("flesh_spoil", 25) {
            if (dead) {
                return@queue
            }
            for (player in dungeonRoomPlayers()) {
                player.damage(random.nextInt(0..Damage.npcMaximum(this, "magic", 0)), source = this) // Guess
            }
            spoil()
        }
    }

    private fun NPC.stomp() {
        queue("flesh_stomp", 5) {
            // Guess
            if (dead) {
                return@queue
            }
            val body = tile.toCuboid(size, size)
            for (player in dungeonRoomPlayers()) {
                if (player.tile !in body) {
                    continue
                }
                // https://runescape.wiki/w/Flesh-spoiler_Haasghenahk
                player.message("The creature slams down on you from above!")
                player.damage(random.nextInt(0..Damage.npcMaximum(this, "crush", 0)), source = this) // Guess
            }
            stomp()
        }
    }

    /**
     * Blasts everyone in the room, ignoring protection prayers and defences
     */
    private fun NPC.eye() {
        queue("flesh_eye", 20) {
            if (dead) {
                return@queue
            }
            anim("flesh_core_eye")
            for (player in dungeonRoomPlayers()) {
                player.damage(random.nextInt(0..Damage.npcMaximum(this, "magic", 0) / 2), source = this) // Guess
            }
            eye()
        }
    }

    private fun NPC.releaseSpawns() {
        val centre = tile.add(size / 2, size / 2)
        val body = tile.toCuboid(size, size)
        val tiles = dungeonRoomBounds().toList()
            .filter { it !in body && !it.solid() }
            .shuffled(random)
            .take(5)
        for (target in tiles) {
            centre.shoot("flesh_spawn_travel", target, flightTime = 90)
        }
        queue("flesh_spawns", 3) {
            if (dead) {
                return@queue
            }
            for (target in tiles) {
                val spawn = NPCs.add(id.replace("static", "add"), target)
                spawn["in_multi_combat"] = true
            }
            queue("flesh_spawns_attack", 1) {
                for (spawn in spawns()) {
                    spawn.anim("flesh_spawn_land")
                    spawn.running = true
                    val player = dungeonRoomPlayers().randomOrNull(random) ?: continue
                    spawn.interactPlayer(player, "Attack")
                }
            }
        }
    }

    private fun NPC.spawns(): List<NPC> = dungeonRoomBounds().toZones(tile.level)
        .flatMap { zone -> NPCs.at(zone) }
        .filter { it.id.startsWith("rand_oclt_eyesplosion_add_") && !it.dead }

    private fun NPC.killSpawns() {
        for (spawn in spawns()) {
            spawn.dead = true
            spawn.mode = PauseMode
            spawn.anim("flesh_spawn_death")
            spawn.despawn(4)
        }
    }

    private fun Tile.solid() = Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)
}

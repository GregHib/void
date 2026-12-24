package content.skill.dungeoneering.boss

import content.entity.combat.hit.Damage
import content.entity.combat.hit.damage
import content.entity.effect.freeze
import content.entity.effect.frozen
import content.entity.effect.frozenImmune
import content.entity.gfx.areaGfx
import content.entity.player.effect.energy.runEnergy
import content.entity.proj.shoot
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.dungeoneering.dungeonRoomPlayers
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random
import kotlin.random.nextInt

/**
 * https://runescape.wiki/w/Necrolord
 */
class Necrolord : Script {
    init {
        npcSpawn("rand_oclt_necrolord_##") {
            // Stands behind the barrier and never moves
            start("movement_delay", Int.MAX_VALUE)
            start("necrolord_raise_cooldown", 40) // Guess
        }

        npcCondition("necrolord_can_bind") { target -> !target.frozen && !target.frozenImmune }

        npcCondition("necrolord_can_raise") { !hasClock("necrolord_raise_cooldown") && skeletons().size < MAX_SKELETONS }

        npcAttack("necrolord", "bind", handler = ::bind)

        npcAttack("necrolord", "drain", handler = ::drain)

        npcAttack("necrolord", "raise", handler = ::raise)

        npcDeath("rand_oclt_necrolord_##") {
            removeSkeletons()
        }

        npcDespawn("rand_oclt_necrolord_##") {
            removeSkeletons()
        }

        npcDeath("rand_oclt_necrolord_add_##") {
            it.dropItems = false
        }
    }

    private fun bind(boss: NPC, target: Character) {
        val damage = random.nextInt(0..Damage.npcMaximum(boss, "magic", 0) / 2) // Guess
        target.damage(damage, delay = 4, source = boss)
        boss.queue("necrolord_bind", 4) {
            if (target.dead || target.frozen) {
                return@queue
            }
            target.freeze(5) // Guess
            (target as? Player)?.message("A magical force stops you from moving.")
        }
    }

    /**
     * Cursed ground which can be avoided by moving away from the targeted spot
     */
    private fun drain(boss: NPC, target: Character) {
        val tile = target.tile
        boss.shoot("vulnerability", tile, delay = 61, flightTime = 59, height = 36, endHeight = 0)
        boss.queue("necrolord_drain", 4) {
            for (player in dungeonRoomPlayers()) {
                if (player.tile.distanceTo(tile) > 1) { // Guess
                    continue
                }
                player.damage(random.nextInt(0..Damage.npcMaximum(this, "magic", 0) / 2), source = this) // Guess
                player.runEnergy /= 2
                player.message("You feel weary.")
            }
        }
    }

    private fun raise(boss: NPC, target: Character) {
        boss.start("necrolord_raise_cooldown", 30) // Guess
        val tile = boss.dungeonRoomBounds().toList()
            .map { Tile(it.x, it.y, boss.tile.level) }
            .filter { it != target.tile && it != boss.tile && it.distanceTo(target.tile) <= 4 && !it.solid() } // Guess
            .randomOrNull(random) ?: return
        boss.shoot("necrolord_raise_travel", tile)
        boss.queue("necrolord_raise_land", 4) {
            areaGfx("necrolord_raise_impact", tile)
        }
        boss.queue("necrolord_raise", 5) {
            val skeleton = NPCs.add(id.replace("necrolord_", "necrolord_add_"), tile)
            // TODO spawn animation, the recorded one isn't in the cache
            skeleton["in_multi_combat"] = true
            val player = dungeonRoomPlayers().randomOrNull(random) ?: return@queue
            skeleton.interactPlayer(player, "Attack")
        }
    }

    private fun NPC.skeletons(): List<NPC> {
        val room = dungeonRoomBounds()
        return room.toZones(tile.level)
            .flatMap { zone -> NPCs.at(zone) }
            .filter { it.id.startsWith("rand_oclt_necrolord_add_") && it.tile in room && !it.dead }
    }

    private fun NPC.removeSkeletons() {
        for (skeleton in skeletons()) {
            NPCs.remove(skeleton)
        }
    }

    private fun Tile.solid() = Collisions.check(this, CollisionFlag.FLOOR or CollisionFlag.OBJECT)

    companion object {
        private const val MAX_SKELETONS = 5
    }
}

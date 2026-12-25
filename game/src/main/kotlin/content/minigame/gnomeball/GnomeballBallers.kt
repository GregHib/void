package content.minigame.gnomeball

import content.entity.combat.hit.directHit
import content.entity.effect.clearTransform
import content.entity.effect.transform
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * The gnome defence: chase and tackle whoever has the ball, and can be tackled themselves.
 */
class GnomeballBallers : Script {

    init {
        timerStart("gnomeball_defence") {
            1
        }

        timerTick("gnomeball_defence") {
            defend(this)
            Timer.CONTINUE
        }

        timerStop("gnomeball_defence") {
            for (npc in nearby(tile)) {
                if (npc.get<Player>("gnomeball_chasing") == this) {
                    stopChasing(npc)
                }
                // Put the game ball away if a gnome still has it
                if (npc.get<Player>("gnomeball_owner") == this && npc.transform.contains("with_ball")) {
                    npc.queue.clear("gnomeball_reset")
                    reset(npc)
                }
            }
        }

        npcOperate("Tackle", "gnome_baller*") { (target) ->
            tackle(target)
        }
    }

    private fun defend(player: Player) {
        val carrying = Gnomeball.hasBall(player)
        var attempted = !carrying || player.hasClock("gnomeball_grace")
        for (npc in nearby(player.tile)) {
            if (!npc.id.startsWith("gnome_baller")) {
                continue
            }
            val chasing = npc.get<Player>("gnomeball_chasing")
            if (!carrying || npc.busy() || npc.tile.distanceTo(home(npc)) > CHASE_RANGE) {
                if (chasing == player) {
                    stopChasing(npc)
                }
                continue
            }
            val distance = npc.tile.distanceTo(player.tile)
            if (!attempted && distance <= 1) {
                attempted = true
                // Time between one gnome diving at the player and the next
                player.start("gnomeball_grace", ATTEMPT_TICKS)
                tryTackle(npc, player)
            } else if (chasing == null && distance <= SIGHT_RANGE) {
                npc["gnomeball_chasing"] = player
                npc.mode = Follow(npc, player)
            }
        }
    }

    private fun tryTackle(npc: NPC, player: Player) {
        // TODO unsure of the chance a gnome tackles the player
        val agility = player.levels.get(Skill.Agility)
        if (random.nextInt(100) >= (80 - agility / 3).coerceAtLeast(40)) {
            fall(npc, player)
            return
        }
        if (!Gnomeball.takeBall(player)) {
            return
        }
        stopChasing(npc)
        npc.mode = PauseMode
        npc.face(player)
        npc.anim("gnome_human_tackle")
        npc.transform(variant(npc, "with_ball"), collision = false)
        npc["gnomeball_owner"] = player
        player["gnomeball_in_play"] = true
        player.face(npc)
        player.anim("human_gnomeball_tackled")
        player.sound("gnomeball_tackled_player")
        player.directHit(random.nextInt(10, 21))
        // Queued with an initial delay rather than delay() so it can be cancelled by a tackle
        npc.queue("gnomeball_reset", HOLD_TICKS) {
            reset(this)
        }
    }

    /**
     * The gnome dives for the player and misses
     */
    private fun fall(npc: NPC, player: Player) {
        stopChasing(npc)
        npc.mode = PauseMode
        npc.steps.clear()
        npc.face(player)
        npc.transform(variant(npc, "fallen"), collision = false)
        npc.anim("gnome_tackle_fail")
        npc.queue("gnomeball_reset", FALLEN_TICKS) {
            anim("gnome_tackle_fail_getup")
            reset(this)
        }
    }

    private suspend fun Player.tackle(npc: NPC) {
        if (!Gnomeball.playing(this) || down(npc)) {
            return
        }
        if (Gnomeball.hasBall(this)) {
            message("You may not tackle when you have a ball.")
            return
        }
        face(npc)
        delay(1)
        if (!Gnomeball.playing(this) || down(npc)) {
            return
        }
        // TODO unsure of the chance of success
        val agility = levels.get(Skill.Agility)
        if (random.nextInt(100) >= 30 + agility / 2) {
            anim("human_gnomeball_tackle_fail", delay = 33)
            npc.anim("gnome_dodge_tackle", delay = 33)
            sound("gnomeball_tackle_miss")
            return
        }
        val recovered = npc.transform.contains("with_ball")
        stopChasing(npc)
        npc.queue.clear("gnomeball_reset")
        npc.mode = PauseMode
        npc.steps.clear()
        anim("human_gnomeball_tackle", delay = 33)
        npc.anim("gnome_tackled", delay = 30)
        sound("gnomeball_tackled_gnome")
        npc.queue("gnomeball_reset", 1) {
            transform(variant(this, "tackled"), collision = false)
            queue("gnomeball_reset", TACKLED_TICKS) {
                anim("gnome_getup")
                reset(this)
            }
        }
        delay(1)
        if (recovered && Gnomeball.playing(this) && !Gnomeball.hasBall(this)) {
            npc.get<Player>("gnomeball_owner")?.clear("gnomeball_in_play")
            // The other gnomes need a moment to react
            Gnomeball.giveBall(this, grace = RECOVERY_TICKS)
        }
    }

    private fun down(npc: NPC): Boolean = npc.transform.contains("tackled") || npc.transform.contains("fallen")

    private fun reset(npc: NPC) {
        val owner = npc.get<Player>("gnomeball_owner")
        if (owner != null && npc.transform.contains("with_ball")) {
            owner.clear("gnomeball_in_play")
        }
        npc.clear("gnomeball_owner")
        npc.clearTransform()
        npc.mode = EmptyMode
    }

    private fun stopChasing(npc: NPC) {
        if (npc.get<Player>("gnomeball_chasing") == null) {
            return
        }
        npc.clear("gnomeball_chasing")
        npc.mode = Wander(npc, home(npc))
    }

    private fun NPC.busy(): Boolean = transformed

    private fun home(npc: NPC): Tile = npc["spawn_tile", npc.tile]

    private fun variant(npc: NPC, suffix: String): String = npc.id.replace("gnome_baller", "gnome_baller_$suffix")

    private fun nearby(tile: Tile): List<NPC> {
        val list = mutableListOf<NPC>()
        for (x in -1..1) {
            for (y in -1..1) {
                list.addAll(NPCs.at(tile.zone.add(x, y)))
            }
        }
        return list
    }

    companion object {
        private const val SIGHT_RANGE = 4
        private const val CHASE_RANGE = 6
        private const val HOLD_TICKS = 100
        private const val TACKLED_TICKS = 11
        private const val FALLEN_TICKS = 6
        private const val ATTEMPT_TICKS = 5
        private const val RECOVERY_TICKS = 10
    }
}

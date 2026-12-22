package content.minigame.gnomeball

import content.entity.combat.hit.directHit
import content.entity.effect.clearTransform
import content.entity.effect.transform
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.mode.Wander
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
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
            }
        }

        npcOperate("Tackle", "gnome_baller*") { (target) ->
            tackle(target)
        }
    }

    private fun defend(player: Player) {
        val carrying = Gnomeball.hasBall(player)
        var tackled = !carrying || player.hasClock("gnomeball_grace")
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
            if (!tackled && distance <= 1 && tackledBy(npc, player)) {
                tackled = true
            } else if (chasing == null && distance <= SIGHT_RANGE) {
                npc["gnomeball_chasing"] = player
                npc.mode = Follow(npc, player)
            }
        }
    }

    private fun tackledBy(npc: NPC, player: Player): Boolean {
        // TODO unsure of the chance a gnome tackles the player
        val agility = player.levels.get(Skill.Agility)
        if (random.nextInt(100) >= (50 - agility / 3).coerceAtLeast(10)) {
            return false
        }
        if (!Gnomeball.takeBall(player)) {
            return false
        }
        stopChasing(npc)
        npc.mode = PauseMode
        npc.face(player)
        npc.anim("gnome_human_tackle")
        npc.transform(variant(npc, "with_ball"), collision = false)
        // TODO unsure of the message, player animation and damage when tackled
        player.message("The gnome tackles you and takes the ball.")
        player.directHit(random.nextInt(10, 21))
        npc.queue("gnomeball_reset") {
            // TODO unsure how long a gnome holds onto the ball
            delay(HOLD_TICKS)
            reset(this)
        }
        return true
    }

    private fun Player.tackle(npc: NPC) {
        if (!Gnomeball.playing(this) || npc.transform.contains("tackled")) {
            return
        }
        face(npc)
        // TODO unsure of the player's tackle animation and the chance of success
        val agility = levels.get(Skill.Agility)
        if (random.nextInt(100) >= 40 + agility / 2) {
            npc.anim("gnome_dodge_tackle", delay = 33)
            message("The gnome dodges your tackle.") // TODO proper message
            return
        }
        val recovered = npc.transform.contains("with_ball") && !Gnomeball.hasBall(this)
        stopChasing(npc)
        npc.queue.clear("gnomeball_reset")
        npc.mode = PauseMode
        npc.steps.clear()
        npc.anim("gnome_tackled", delay = 30)
        npc.transform(variant(npc, "tackled"), collision = false)
        if (recovered) {
            Gnomeball.giveBall(this)
            message("You tackle the gnome and get the ball back.") // TODO proper message
        } else {
            message("You tackle the gnome.") // TODO proper message
        }
        npc.queue("gnomeball_reset") {
            delay(TACKLED_TICKS)
            anim("gnome_getup")
            reset(this)
        }
    }

    private fun reset(npc: NPC) {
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
        private const val HOLD_TICKS = 10
        private const val TACKLED_TICKS = 11
    }
}

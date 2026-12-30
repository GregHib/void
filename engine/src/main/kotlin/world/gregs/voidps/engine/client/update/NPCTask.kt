package world.gregs.voidps.engine.client.update

import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.update.iterator.TaskIterator
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.mode.DefaultMode
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.move.Movement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.npc.flagTransform
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class NPCTask(
    iterator: TaskIterator<NPC>,
    override val characters: Iterable<NPC> = NPCs,
) : CharacterTask<NPC>(iterator) {

    /**
     * Npcs are first processed the tick after they're added, no matter which stage added them.
     */
    override fun predicate(character: NPC): Boolean = character.spawnTick != GameLoop.tick

    override fun run(character: NPC) {
        checkDelay(character)
        lifecycle(character)
        if (!NPCs.contains(character)) {
            return
        }
        if (character.mode == EmptyMode) {
            // An idle familiar (its owner still has it as their follower) resumes following its
            // owner rather than wandering or standing still after a fight ends.
            val ownerIndex = character.ownerIndex
            val owner = if (ownerIndex != -1) Players.indexed(ownerIndex) else null
            if (owner != null && owner["follower_index", -1] == character.index) {
                character.mode = Follow(character, owner)
            } else {
                val mode = DefaultMode.get(character)
                if (mode != null) {
                    character.mode = mode
                }
            }
        }
        healthRegen(character)
        character.softTimers.run()
        if (!NPCs.contains(character)) {
            return
        }
        character.queue.tick()
        if (!NPCs.contains(character)) {
            return
        }
        stopBlockedWalk(character)
        character.mode.tick()
        checkTileFacing(character)
    }

    /**
     * Blocked steps stay queued in case the way clears, so an npc walking somewhere wouldn't return to its default mode.
     * Interactions, following and combat are left to keep trying.
     */
    private fun stopBlockedWalk(npc: NPC) {
        if (npc.delayed || npc.hasClock("movement_delay")) {
            return
        }
        if (npc.mode.javaClass != Movement::class.java || npc.steps.isEmpty() || npc.steps.blockedTicks <= Movement.BLOCKED_TICKS) {
            return
        }
        npc.steps.clear()
        npc.mode = EmptyMode
    }

    private fun lifecycle(npc: NPC) {
        if (npc.delayed) {
            return
        }
        if (npc.lifecycle == 0) {
            return
        }
        if (npc.lifecycle > 0) {
            if (--npc.lifecycle == 0) {
                if (npc.hide) {
                    // Respawn
                    reset(npc)
                    Spawn.npc(npc)
                } else {
                    // Revert
                    npc.visuals.transform.id = npc.def.id
                    npc.flagTransform()
                    npc.transformId = npc.id
                }
            }
        } else if (npc.queue.contains("death")) {
            return
        } else if (++npc.lifecycle == 0) {
            // Despawn
            NPCs.remove(npc)
        }
    }

    private fun reset(npc: NPC) {
        npc.clearAnim()
        npc.hide = false
        npc.dead = false
        npc.mode = EmptyMode
        npc.levels.clear()
        val respawn = npc.get<Tile>("respawn_tile") ?: return
        npc.tele(respawn)
        val dir = npc.get<Direction>("respawn_direction") ?: return
        npc.face(dir)
    }

    private fun healthRegen(character: NPC) {
        if (character.dead) {
            return
        }
        if (character.levels.get(Skill.Constitution) >= character.levels.getMax(Skill.Constitution)) {
            if (character.regenCounter < character.def.regenRate) {
                character.regenCounter++
            }
            return
        }
        if (character.hasClock("under_attack")) {
            return
        }
        if (character.regenCounter++ < character.def.regenRate) {
            return
        }
        character.levels.restore(Skill.Constitution, 10)
        character.regenCounter = 0
    }
}

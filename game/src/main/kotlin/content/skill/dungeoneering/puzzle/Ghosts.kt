package content.skill.dungeoneering.puzzle

import content.entity.effect.clearTransform
import content.entity.effect.transform
import content.entity.proj.shoot
import content.skill.dungeoneering.DungeonMap
import content.skill.dungeoneering.DungeonNPCs
import content.skill.dungeoneering.DungeonRoom
import content.skill.dungeoneering.dungeonMap
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.random
import world.gregs.voidps.engine.map.collision.random as randomTile

/**
 * A group of ghosts where the strong one passes its strength on to another when hurt
 */
class Ghosts : Script {

    init {
        npcCombatDamage("rand_runt_*") { (_, _, damage) ->
            if (damage > 0) {
                passStrength(this)
            }
        }
    }

    private fun passStrength(ghost: NPC) {
        // TODO the exact swap rule is unknown, recorded swaps are at least 20 ticks apart
        if (!ghost.transformId.startsWith("rand_runt_strong_") || !alive(ghost) || ghost.hasClock("ghost_swap_delay")) {
            return
        }
        val dungeon = ghost.dungeonMap ?: return
        val room = dungeon.room(ghost.tile) ?: return
        // TODO nothing is passed on if the strong ghost dies
        val other = room.npcs(dungeon, "rand_runt_").filter { it != ghost && alive(it) }.randomOrNull(random) ?: return
        ghost.start("ghost_swap_delay", SWAP_DELAY)
        other.start("ghost_swap_delay", SWAP_DELAY)
        ghost.shoot("strong_ghost_swap", other, delay = 21, height = 150, endHeight = 40)
        ghost.queue("ghost_swap", 1) {
            swap(ghost, other)
        }
    }

    private fun swap(strong: NPC, weak: NPC) {
        if (!alive(strong) || !alive(weak)) {
            return
        }
        val strongId = strong.transformId
        val weakId = weak.transformId
        change(weak, strongId)
        change(strong, weakId)
    }

    private fun change(ghost: NPC, id: String) {
        if (id == ghost.id) {
            ghost.clearTransform()
        } else {
            ghost.transform(id)
        }
    }

    private fun alive(ghost: NPC): Boolean = !ghost.dead && ghost.levels.get(Skill.Constitution) > 0

    companion object {
        private const val SWAP_DELAY = 20

        fun spawn(dungeon: DungeonMap, room: DungeonRoom, level: Int) {
            val tier = (10 downTo 1).firstOrNull { NPCDefinitions.get("rand_runt_strong_$it").combat <= level } ?: 1
            val bounds = DungeonRoom.dungeonRoomBounds(dungeon.tile(room))
            for (i in 0..dungeon.playerCount) {
                val tile = bounds.randomTile() ?: continue
                val strength = if (i == 0) "strong" else "weak"
                DungeonNPCs.add(dungeon, room, "rand_runt_${strength}_$tier", tile)
            }
        }
    }
}

package world.gregs.voidps.engine.entity.character.npc

import com.github.michaelbull.logging.InlineLogger
import world.gregs.voidps.engine.timedLoad

private val logger = InlineLogger("NPCSpawns")

/**
 * Adds the npcs from the last [NPCSpawnLoader] run to the world.
 */
fun loadNpcSpawns() {
    timedLoad("npc spawn") {
        val spawns = NPCSpawnLoader.spawns
        for (spawn in spawns) {
            try {
                NPCs.add(spawn.id, spawn.tile, spawn.direction)
            } catch (e: Exception) {
                logger.error(e) { "Error spawning npc '${spawn.id}' at ${spawn.tile}." }
            }
        }
        spawns.size
    }
}

/**
 * Removes every npc and adds the spawns again.
 */
fun reloadNpcSpawns() {
    NPCs.clear()
    loadNpcSpawns()
}

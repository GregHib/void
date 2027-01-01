package content.activity.treasure_trails

import content.activity.treasure_trails.ClueScroll.Companion.clueStep
import content.entity.combat.killer
import content.entity.player.bank.ownsItem
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.floor.FloorItems

/**
 * Crates, drawers and chests searched for the next clue, some of which are locked.
 */
class ClueSearching : Script {

    init {
        // Crates, drawers and chests with nothing else in them
        objectOperate("Search") { (target) ->
            ClueScroll.search(this, target)
        }

        objectOperate("Open") { (target) ->
            ClueScroll.search(this, target)
        }

        val droppers = Tables.get("clue_steps").rows().flatMap { row -> row.npcListOrNull("key_npcs") ?: emptyList() }.toSet()
        npcDeath(droppers.joinToString(",")) {
            val killer = killer
            val player = (if (killer is NPC) Players.indexed(killer.ownerIndex) else killer as? Player) ?: return@npcDeath
            val step = player.clueStep { it.npcListOrNull("key_npcs")?.contains(id) == true } ?: return@npcDeath
            val key = step.item("key")
            if (player.ownsItem(key)) {
                return@npcDeath
            }
            val tile = tile
            World.queue("clue_key_$index", DEATH_TICKS) {
                FloorItems.add(tile, key, revealTicks = FloorItems.NEVER, disappearTicks = 200, owner = player)
            }
        }
    }

    private companion object {
        // Keys land with the rest of the loot rather than under the still standing npc
        private const val DEATH_TICKS = 5
    }
}

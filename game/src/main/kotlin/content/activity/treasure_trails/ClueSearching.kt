package content.activity.treasure_trails

import content.entity.combat.killer
import content.entity.player.bank.ownsItem
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.config.RowDefinition
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnObjectInteract
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

/**
 * Crates, drawers and chests searched for the next clue, some of which are locked.
 */
class ClueSearching(val trail: TreasureTrail) : Script {

    init {
        objectIntercept({ step(it) != null }) { interact ->
            val step = step(interact) ?: return@objectIntercept
            if (unlock(step, interact)) {
                anim("take")
                delay(1)
                trail.complete(this, step.rowId)
            }
        }

        val droppers = Tables.get("clue_steps").rows().flatMap { row -> row.npcListOrNull("key_npcs") ?: emptyList() }.toSet()
        npcDeath(droppers.joinToString(",")) {
            val killer = killer
            val player = (if (killer is NPC) Players.indexed(killer.ownerIndex) else killer as? Player) ?: return@npcDeath
            val step = trail.step(player) { it.npcListOrNull("key_npcs")?.contains(id) == true } ?: return@npcDeath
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

    private fun Player.step(interact: PlayerOnObjectInteract): RowDefinition? {
        if (interact.option != "Search" && interact.option != "Open") {
            return null
        }
        return trail.step(this) { it.string("type") == "search" && interact.target.tile in it.tileList("tiles") }
    }

    private fun Player.unlock(step: RowDefinition, interact: PlayerOnObjectInteract): Boolean {
        val key = step.itemOrNull("key") ?: return true
        if (!inventory.remove(key)) {
            message("The ${interact.target.def(this).name.lowercase().removeSuffix("s")} is locked.")
            return false
        }
        sound("unlock")
        message("You unlock it with your key.") // TODO proper message
        return true
    }

    private companion object {
        // Keys land with the rest of the loot rather than under the still standing npc
        private const val DEATH_TICKS = 5
    }
}

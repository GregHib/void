package content.minigame.mobilising_armies

import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.areaSound
import world.gregs.voidps.engine.entity.character.player.Teleport
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Tile

/**
 * The officer tower: Serjeant Cole's basement is open to everyone, each floor above needs the rank of its officer.
 */
class OfficerTower : Script {

    init {
        objectOperate("Enter", "mobilising_armies_officer_tower_door,mobilising_armies_officer_tower_door_opened") { (target) ->
            // The door stands on the south edge of its tile
            val inside = target.tile.add(y = -1)
            val outside = tile.y >= target.tile.y
            val rank = Tables.int("mobilising_armies_officers.commander_loman.rank")
            if (outside && get("mobilising_armies_rank", 0) < rank) {
                message("You need a Rank of $rank to enter the officer tower.") // TODO proper message
                return@objectOperate
            }
            walkOverDelay(if (outside) target.tile else inside)
            open(target.tile)
            walkOverDelay(if (outside) inside else target.tile)
        }

        objTeleportTakeOff("Climb-up", "mobilising_armies_stairs_up") { target, _ ->
            // The basement is the first officer's floor, the tower's levels follow
            val floor = if (target.tile.y > 9000) 1 else target.tile.level + 2
            val officers = Tables.get("mobilising_armies_officers").rows()
            val guard = officers.first { it.int("tier") == floor }
            val needed = officers.first { it.int("tier") == floor + 1 }.int("rank")
            val rank = get("mobilising_armies_rank", 0)
            if (rank >= needed) {
                return@objTeleportTakeOff Teleport.CONTINUE
            }
            // Footage, July 2009
            npc<Angry>(guard.rowId, "Hey! You need a Rank of $needed to go\nup to the next level.\nYou currently only have a Rank of $rank.")
            Teleport.CANCEL
        }
    }

    /**
     * Swings both leaves of the door at [tile] open for as long as it takes to walk through, it still stops everyone else.
     * The leaves are part of the doorposts either side, which change along with the doorway between them.
     */
    private fun open(tile: Tile) {
        val door = GameObjects.findOrNull(tile, "mobilising_armies_officer_tower_door") ?: return
        door.replace("mobilising_armies_officer_tower_door_opened", ticks = OPEN_TICKS, collision = false) { areaSound("door_close", tile) }
        for ((x, side) in listOf(-1 to "left", 1 to "right")) {
            GameObjects.findOrNull(tile.addX(x), "mobilising_armies_officer_tower_door_${side}_closed")
                ?.replace("mobilising_armies_officer_tower_door_${side}_opened", ticks = OPEN_TICKS, collision = false)
        }
        areaSound("door_open", tile)
    }

    private companion object {
        private const val OPEN_TICKS = 3
    }
}

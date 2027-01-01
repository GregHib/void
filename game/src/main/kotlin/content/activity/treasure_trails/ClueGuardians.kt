package content.activity.treasure_trails

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.map.collision.blocked
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.random

/**
 * Wizards and double agents sent after players on harder clues
 * https://runescape.wiki/w/Double_agent
 */
class ClueGuardians : Script {
    init {
        npcDeath("saradomin_wizard,zamorak_wizard,double_agent*,guthix_wizard*") {
            owner?.set("clue_guardian_defeated", get("clue", ""))
        }

        canAttack("saradomin_wizard,zamorak_wizard,double_agent*,guthix_wizard*") { target ->
            if (target.owner != this) {
                message("It's not after you.")
            }
            target.owner == this
        }
    }

    companion object {
        /**
         * Make sure the guardian of [clue] has been defeated, sending [id] after the player if not.
         */
        fun Player.guardedClue(clue: String, id: String, shout: String): Boolean {
            if (get("clue_guardian_defeated", "") == clue) {
                return false
            }
            val current = NPCs.indexed(get("clue_guardian_index", -1))
            if (current != null && current.owner == this && current.id == id && current["clue", ""] == clue) {
                current.interactPlayer(this, "Attack")
                return true
            }
            val guardian = spawnClueNpc(id)
            guardian["clue"] = clue
            set("clue_guardian_index", guardian.index)
            guardian.say(shout)
            guardian.interactPlayer(this, "Attack")
            return true
        }

        fun Player.spawnClueNpc(id: String, ticks: Int = 500): NPC {
            // Never the far side of a wall or fence, where the player couldn't get to them
            val direction = Direction.all.filterNot { blocked(tile, it) }.randomOrNull(random) ?: Direction.NONE
            val npc = NPCs.add(id, tile.add(direction), ticks = ticks, owner = this)
            npc.gfx("random_event_puff")
            return npc
        }
    }
}

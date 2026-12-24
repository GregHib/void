package content.skill.dungeoneering.puzzle

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

/**
 * Jump across a gap to find the planks needed to repair the bridge for everyone else
 */
class BrokenPlankBridge : Script {

    init {
        // TODO agility requirement and failing
        objectOperate("Jump", "inconvenient_planks_bridge_unfixed_*") { (target) ->
            val opposite = opposite(target, tile) ?: return@objectOperate
            val direction = opposite.delta(tile).toDirection()
            face(direction)
            anim("jump_plank_bridge")
            delay(1)
            exactMoveDelay(opposite, delay = 30, direction = direction)
        }

        objectOperate("Repair", "inconvenient_planks_bridge_unfixed_*") { (target) ->
            if (!inventory.contains("wooden_plank")) {
                message("You need something to repair the bridge with.")
                return@objectOperate
            }
            if (!inventory.remove("wooden_plank", 5)) {
                message("You need five planks to repair the bridge.")
                return@objectOperate
            }
            anim("repair_plank_bridge")
            delay(2)
            target.replace(target.id.replace("unfixed", "fixed"))
        }

        objectOperate("Raid", "inconvenient_planks_crate_wood_*") {
            if (!inventory.add("wooden_plank")) {
                message("You don't have enough inventory space.") // TODO proper message
                return@objectOperate
            }
            anim("raid_plank_crate")
            sound("raid_plank_crate")
        }
    }

    /**
     * Tile on the other side of the gap, null when not standing at either end of it
     */
    private fun opposite(bridge: GameObject, tile: Tile): Tile? {
        val vertical = bridge.height > bridge.width
        val start = if (vertical) bridge.y - 1 else bridge.x - 1
        val end = if (vertical) bridge.y + bridge.height else bridge.x + bridge.width
        return when (if (vertical) tile.y else tile.x) {
            start -> if (vertical) tile.copy(y = end) else tile.copy(x = end)
            end -> if (vertical) tile.copy(y = start) else tile.copy(x = start)
            else -> null
        }
    }
}

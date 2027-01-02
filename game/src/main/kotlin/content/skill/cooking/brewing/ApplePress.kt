package content.skill.cooking.brewing

import content.entity.gfx.areaGfx
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace
import world.gregs.voidps.type.Direction

/**
 * https://runescape.wiki/w/Apple_mush?oldid=3837494
 */
class ApplePress : Script {

    init {
        itemOnObjectOperate("cooking_apple", "*_applebarrel_empty") { (target) ->
            if (!has(Skill.Cooking, 14, message = true)) {
                return@itemOnObjectOperate
            }
            if (!inventory.contains("cooking_apple", 4)) {
                message("You need four cooking apples to make apple mush.") // TODO proper message
                return@itemOnObjectOperate
            }
            if (!inventory.contains("bucket")) {
                message("You need a bucket to collect the apple mush.") // TODO proper message
                return@itemOnObjectOperate
            }
            crush(target)
        }
    }

    private suspend fun Player.crush(barrel: GameObject) {
        val start = barrel.tile.addY(1)
        walkToDelay(start)
        if (tile != start || GameObjects.findOrNull(barrel.tile, barrel.id) == null) {
            return
        }
        // Stays full until the mush has been collected
        barrel.replace(barrel.id.replace("_empty", "_mush"), ticks = 14)
        anim("human_applecrush")
        areaGfx("farming_applebarrel_forcrush", barrel.tile)
        sound("squish_apples")
        exactMoveDelay(barrel.tile, direction = Direction.SOUTH)
        // The animation jumps back out after 180 client ticks and finishes after 243
        delay(5)
        exactMoveDelay(barrel.tile.addY(-1), direction = Direction.SOUTH)
        delay(1)
        walkToDelay(barrel.tile.add(2, 1))
        face(barrel.tile.add(1, 1))
        // Taken together at the end so nothing is lost when logging out part way through
        val collected = inventory.transaction {
            remove("cooking_apple", 4)
            replace("bucket", "apple_mush")
        }
        if (!collected) {
            return
        }
        sound("farming_fill")
        message("You fill a bucket with apple mush.") // TODO proper message
    }
}

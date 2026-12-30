package content.bot.behaviour.condition

import content.bot.behaviour.action.BotInteractFloorItem
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.map.Spiral

/**
 * Number of floor items the player can see matching [id] within [radius] tiles is between [min] and [max].
 */
data class BotFloorItemNearby(val id: String, val radius: Int, val min: Int? = null, val max: Int? = null) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        var count = 0
        for (tile in Spiral.spiral(player.tile, radius)) {
            for (item in FloorItems.at(tile)) {
                if (wildcardEquals(id, item.id) && BotInteractFloorItem.visible(player, item)) {
                    count++
                }
            }
        }
        return inRange(count, min, max)
    }
}

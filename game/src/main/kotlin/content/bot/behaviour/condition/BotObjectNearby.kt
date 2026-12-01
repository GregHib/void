package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.event.wildcardEquals
import world.gregs.voidps.engine.map.Spiral

/**
 * Number of objects matching [id] within [radius] tiles is between [min] and [max].
 */
data class BotObjectNearby(val id: String, val radius: Int, val min: Int? = null, val max: Int? = null) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        var count = 0
        for (tile in Spiral.spiral(player.tile, radius)) {
            for (obj in GameObjects.at(tile)) {
                if (wildcardEquals(id, obj.id)) {
                    count++
                }
            }
        }
        return Condition.inRange(count, min, max)
    }
}

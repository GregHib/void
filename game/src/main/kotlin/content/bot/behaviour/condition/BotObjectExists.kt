package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects

/**
 * Object [id] exists at [x], [y] on [level], or the player's level when null
 */
data class BotObjectExists(val id: String, val x: Int, val y: Int, val level: Int? = null) : Condition(900) {
    override fun keys() = setOf("obj:$id")
    override fun events() = setOf("object")
    override fun check(player: Player) = GameObjects.findOrNull(player.tile.copy(x, y, level ?: player.tile.level), id) != null
}

package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

/**
 * Reactive action which stops a bot inside [area] from chasing a player out of it, although it carries on with one it can
 * attack from where it is. Bots which are still on their way to the area aren't held back.
 */
data class BotLeash(val area: String) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val area = Areas[area]
        val target = BotFightPlayer.engaged(bot) ?: return null
        if (bot.tile in area && target.tile !in area && !inReach(bot.player, target.tile)) {
            bot.player.mode = EmptyMode
            bot.chase = null
        }
        return null
    }

    companion object {
        /**
         * Whether [player] can attack someone at [tile] without moving
         */
        fun inReach(player: Player, tile: Tile, magic: Boolean = player.contains("autocast")): Boolean {
            val range = if (magic) MAGIC_RANGE else player.equipped(EquipSlot.Weapon).def["attack_range", 1]
            return player.tile.distanceTo(tile) <= range
        }

        private const val MAGIC_RANGE = 10
    }
}

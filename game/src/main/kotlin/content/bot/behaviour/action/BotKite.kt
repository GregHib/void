package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BotWorld
import content.entity.effect.frozen
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.instruction.Walk
import world.gregs.voidps.type.Tile

/**
 * Stepping away from a target who's frozen, so they can't fight back with melee
 */
object BotKite {
    private const val MAX_DISTANCE = 5

    /**
     * Remembers where the fight with [target] started, so [stepAway] doesn't wander off
     */
    fun anchor(bot: Bot, target: Player) {
        val current = bot.player.get<Int>("bot_kite_anchor_target")
        if (current == target.index) return
        bot.player["bot_kite_anchor"] = bot.tile
        bot.player["bot_kite_anchor_target"] = target.index
    }

    fun stepAway(bot: Bot, world: BotWorld, target: Player, area: String?): Boolean {
        if (!target.frozen) return false
        if (bot.tile.distanceTo(target.tile) > 2) return false
        val dx = (bot.tile.x - target.tile.x).coerceIn(-1, 1)
        val dy = (bot.tile.y - target.tile.y).coerceIn(-1, 1)
        if (dx == 0 && dy == 0) return false
        val kx = bot.tile.x + dx * 2
        val ky = bot.tile.y + dy * 2
        val dest = Tile(kx, ky, bot.tile.level)
        val anchor = bot.player.get<Tile>("bot_kite_anchor")
        if (anchor != null && dest.distanceTo(anchor) > MAX_DISTANCE) return false
        if (area != null && dest !in Areas[area]) return false
        return world.execute(bot.player, Walk(kx, ky))
    }
}

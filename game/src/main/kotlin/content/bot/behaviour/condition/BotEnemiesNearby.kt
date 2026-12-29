package content.bot.behaviour.condition

import content.bot.Bot
import content.entity.combat.Target
import content.minigame.castle_wars.CastleWars
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players

/**
 * Number of attackable players within [radius] tiles is between [min] and [max].
 * Lets bots switch between fighting and other objectives, e.g. attacking a door when no enemies are around.
 */
data class BotEnemiesNearby(val radius: Int, val min: Int? = null, val max: Int? = null) : Condition(1) {
    override fun keys() = emptySet<String>()
    override fun events() = emptySet<String>()
    override fun check(player: Player): Boolean {
        // Stop counting once the result can't change
        val limit = when {
            max != null -> max + 1
            min != null -> min
            else -> return true
        }
        if (limit <= 0 || !Target.canAttackPlayers(player)) {
            return inRange(0, min, max)
        }
        val team = Target.alliedTeam(player)
        var count = 0
        Players.forEachInRadius(player.tile, radius) { other ->
            if (count >= limit || other === player || other.dead || player.get<Bot>("bot")?.ignores(other) == true) {
                return@forEachInRadius
            }
            if (team != null && CastleWars.playingTeam(other) == team) {
                return@forEachInRadius
            }
            if (Target.attackable(player, other, message = false)) {
                count++
            }
        }
        return inRange(count, min, max)
    }
}

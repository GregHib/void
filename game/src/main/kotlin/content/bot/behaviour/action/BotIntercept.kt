package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.Condition
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.client.instruction.InteractPlayer

/**
 * Reactive action which drops whatever the bot is doing, such as walking somewhere or setting up barricades,
 * to attack the nearest enemy in [radius] matching [priority] as soon as there is one.
 * While [chase] holds the bot follows its target up and down stairs and ladders, even when no [BotFightPlayer] action is running.
 * The activity's own actions carry on once the fight is over.
 */
data class BotIntercept(
    val priority: Condition,
    val radius: Int = 10,
    val condition: Condition? = null,
    val chase: Condition? = null,
) : BotAction {

    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState? {
        val player = bot.player
        if (player.dead || (condition != null && !condition.check(player))) {
            return null
        }
        val following = if (chase != null && chase.check(player)) bot.chase else null
        if (following != null && following.update(bot, world, radius) != null) {
            return null
        }
        val engaged = (bot.mode as? PlayerOnPlayerInteract)?.target ?: (bot.mode as? CombatMovement)?.target as? Player
        if (engaged != null && priority.check(engaged)) {
            follow(bot, engaged)
            return null
        }
        val target = BotFightPlayer.nearestEnemy(bot, radius, priority) ?: return null
        val option = player.options.indexOf("Attack")
        if (option == -1 || !world.execute(player, InteractPlayer(target.index, option))) {
            return null
        }
        follow(bot, target)
        // Following the route would walk the bot away from its target
        while (bot.frames.size > 1) {
            bot.frames.pop()
        }
        return null
    }

    private fun follow(bot: Bot, target: Player) {
        if (chase != null && chase.check(bot.player) && bot.chase?.target !== target) {
            bot.chase = BotChase(target)
        }
    }
}

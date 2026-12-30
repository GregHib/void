package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.entity.effect.frozen
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterface

/**
 * Plants mithril seeds to get out from under a player who keeps standing there while the bot is frozen, see [BotStepUnder]
 */
object BotPlantSeeds : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (!player.frozen || player.delayed) {
            player.clear(COVERED)
            return BehaviourState.Success
        }
        val covered = Players.at(player.tile).any { it != player && !it.dead && BotFightPlayer.enemiesAt(bot, player.tile).contains(it) }
        if (!covered) {
            return BehaviourState.Success
        }
        // Takes a moment to notice, and isn't worth it for the last few ticks
        val noticed = player.inc(COVERED) >= NOTICE_TICKS
        if (!noticed || player.remaining("frozen") <= PLANT_TICKS || player.hasClock(PLANTED)) {
            return BehaviourState.Success
        }
        val index = player.inventory.indexOf("mithril_seeds")
        if (index == -1) {
            return BehaviourState.Success
        }
        player.start(PLANTED, PLANT_TICKS)
        val item = player.inventory[index].def
        world.execute(player, InteractInterface(149, 0, item.id, index, item.options.indexOf("Plant")))
        return BehaviourState.Success
    }

    private const val COVERED = "bot_covered_ticks"
    private const val PLANTED = "bot_planted_seeds"
    private const val NOTICE_TICKS = 3
    private const val PLANT_TICKS = 6
}

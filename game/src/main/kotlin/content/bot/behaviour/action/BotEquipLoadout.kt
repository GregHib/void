package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.condition.BotEquipmentSetup
import content.bot.behaviour.condition.Condition

/**
 * Re-equips any of the activity's equipment, including the loadout bound to the bot, which has ended up in the inventory.
 */
data class BotEquipLoadout(val condition: Condition? = null) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val setup = frame.behaviour.setup.firstOrNull { it is BotEquipmentSetup } as? BotEquipmentSetup ?: return BehaviourState.Success
        return BotSwitchSetup(setup.items, condition).update(bot, world, frame)
    }
}

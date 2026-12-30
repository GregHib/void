package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.skill.summoning.hasBeastOfBurden
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.inv.beastOfBurden
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterface

/**
 * Takes everything there's space for from a beast of burden once no more than [food] pieces of food are left
 */
data class BotTakeFamiliarItems(val food: Int) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (!player.hasBeastOfBurden() || player.beastOfBurden.isEmpty() || player.inventory.isFull()) {
            return BehaviourState.Success
        }
        if (player.inventory.items.count { it.isNotEmpty() && it.def.options.contains("Eat") } > food) {
            return BehaviourState.Success
        }
        val component = InterfaceDefinitions.getComponent(ORB, "take_bob") ?: return BehaviourState.Failed(Reason.Invalid("No take option found on $ORB."))
        val option = component.options?.indexOf("Take BoB") ?: -1
        if (!world.execute(player, InteractInterface(InterfaceDefinitions.get(ORB).id, InterfaceDefinitions.getComponentId(ORB, "take_bob")!!, -1, -1, option))) {
            return BehaviourState.Failed(Reason.Invalid("Invalid $ORB interaction: $option"))
        }
        return BehaviourState.Wait(1, BehaviourState.Success)
    }

    private companion object {
        private const val ORB = "summoning_orb"
    }
}

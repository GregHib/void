package content.bot.behaviour.action

import content.bot.Bot
import content.bot.behaviour.BehaviourFrame
import content.bot.behaviour.BehaviourState
import content.bot.behaviour.BotWorld
import content.bot.behaviour.Reason
import content.bot.behaviour.condition.Condition
import content.skill.summoning.follower
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasMax
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.client.instruction.InteractInterface

/**
 * Summons a familiar from the first pouch in the inventory the bot has the level for, when it doesn't already have a follower.
 * No-ops once the pouches run out, so the pouch is used up and the familiar only summoned once.
 */
data class BotSummonFamiliar(val condition: Condition? = null) : BotAction {
    override fun update(bot: Bot, world: BotWorld, frame: BehaviourFrame): BehaviourState {
        val player = bot.player
        if (player.follower != null || (condition != null && !condition.check(player))) {
            return BehaviourState.Success
        }
        val inv = player.inventory
        for (index in inv.indices) {
            val item = inv[index]
            if (item.isEmpty() || !item.id.endsWith("_pouch")) {
                continue
            }
            val option = item.def.options.indexOf("Summon")
            val level = EnumDefinitions.intOrNull("summoning_pouch_levels", item.def.id)
            if (option == -1 || level == null || !player.hasMax(Skill.Summoning, level)) {
                continue
            }
            if (!world.execute(player, InteractInterface(149, 0, item.def.id, index, option))) {
                return BehaviourState.Failed(Reason.Invalid("Invalid familiar summon: ${item.id} $index $option"))
            }
            return BehaviourState.Wait(1, BehaviourState.Running)
        }
        return BehaviourState.Success
    }
}

package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player

data class BotNotCondition(val child: Condition) : Condition(child.priority) {
    override fun keys(): Set<String> = child.keys()
    override fun events(): Set<String> = child.events()
    override fun check(player: Player): Boolean = !child.check(player)
}

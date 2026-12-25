package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

data class BotEquipmentSetup(val items: Map<EquipSlot, BotItem>) : Condition(90) {
    override fun keys() = items.values.flatMap { entry -> entry.ids.map { "item:$it" } }.toSet()
    override fun events() = setOf("inv:worn_equipment")

    override fun check(player: Player) = items.all { (slot, entry) -> entry.wornBy(player, slot) }
}

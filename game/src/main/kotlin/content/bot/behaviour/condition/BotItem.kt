package content.bot.behaviour.condition

import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirements
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.hasRequirementsToUse
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

data class BotItem(
    val ids: Set<String>,
    val min: Int? = null,
    val max: Int? = null,
    val usable: Boolean = false,
    val equippable: Boolean = false,
) {
    /**
     * The id to give when handing this item out: the first unnoted, undegraded option, otherwise the first which isn't "empty"
     */
    val primaryId: String?
        get() = ids.firstOrNull { it != "empty" && !it.endsWith("_noted") && !it.endsWith("_broken") } ?: ids.firstOrNull { it != "empty" }

    /**
     * Whether the item [player] has equipped in [slot] satisfies this entry
     */
    fun wornBy(player: Player, slot: EquipSlot): Boolean {
        val item = player.equipped(slot)
        if (ids.contains("empty")) {
            return item.isEmpty()
        }
        if (!ids.contains(item.id)) {
            return false
        }
        if (!Condition.inRange(item.amount, min, max)) {
            return false
        }
        if (usable && item.amount > 0 && !player.hasRequirementsToUse(item)) {
            return false
        }
        if (equippable && item.amount > 0 && !player.hasRequirements(item)) {
            return false
        }
        return true
    }
}

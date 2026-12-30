package content.bot.behaviour.condition

import world.gregs.voidps.engine.data.definition.ItemDefinitions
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
     * Whether [id] is one of [ids] or what's left of it after being used, barrows armour turns into another item
     * as soon as it's worn in combat. Jewellery and shields which ran out of charges can't do the same as before so don't count.
     */
    fun matches(id: String): Boolean = ids.contains(id) || (id.isNotEmpty() && ids.any { generateSequence(it, ::degraded).contains(id) })

    private fun degraded(id: String): String? {
        val definition = ItemDefinitions.getOrNull(id)?.takeIf { it.contains("deplete") } ?: return null
        return definition.getOrNull<String>("degrade")?.takeIf { it != "destroy" && !it.endsWith("_broken") }
    }

    /**
     * Whether the item [player] has equipped in [slot] satisfies this entry
     */
    fun wornBy(player: Player, slot: EquipSlot): Boolean {
        val item = player.equipped(slot)
        if (ids.contains("empty")) {
            return item.isEmpty()
        }
        if (!matches(item.id)) {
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

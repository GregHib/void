package world.gregs.voidps.engine.inv.stack

import world.gregs.voidps.engine.data.definition.ItemDefinitions

/**
 * Stacks all items except those holding their own charges, as the charge is kept in place of an amount
 */
object ChargelessStack : ItemStackingRule {
    override fun stackable(id: String): Boolean {
        val definition = ItemDefinitions.getOrNull(id) ?: return true
        return !ItemDefinitions.chargeable(definition)
    }
}

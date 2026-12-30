package content.bot.behaviour.loadout

import world.gregs.voidps.cache.definition.data.ItemDefinition
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.EquipType
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.slot
import world.gregs.voidps.engine.entity.item.type
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

/**
 * An item's equip information cached to avoid param lookups when selecting gear.
 */
data class GearItem(
    val id: String,
    val slot: EquipSlot,
    val twoHanded: Boolean,
    val requirements: List<Pair<Skill, Int>>,
    val useRequirements: List<Pair<Skill, Int>> = emptyList(),
    val members: Boolean = false,
) {
    private val allowed: Boolean
        get() = World.members || !members

    fun canEquip(player: Player): Boolean = allowed && player.meets(requirements)

    /**
     * Whether [player] has the levels to use this item as a tool (e.g. mining level for a pickaxe)
     */
    fun canUse(player: Player): Boolean = allowed && player.meets(useRequirements)

    companion object {
        fun of(id: String): GearItem? {
            val def = ItemDefinitions.getOrNull(id) ?: return null
            val use = requirements(def, "use").ifEmpty { pouchRequirements(def) }
            return GearItem(id, def.slot, def.type == EquipType.TwoHanded, requirements(def, "equip"), use, def.members)
        }

        /**
         * Summoning pouches have no use requirement param, their level comes from the pouch enum
         */
        private fun pouchRequirements(def: ItemDefinition): List<Pair<Skill, Int>> {
            val level = EnumDefinitions.intOrNull("summoning_pouch_levels", def.id) ?: return emptyList()
            return listOf(Skill.Summoning to level)
        }

        private fun requirements(def: ItemDefinition, type: String): List<Pair<Skill, Int>> {
            val requirements = mutableListOf<Pair<Skill, Int>>()
            for (i in 1..6) {
                val index: Int = def.getOrNull("${type}_skill_$i") ?: break
                val level: Int = def.getOrNull("${type}_level_$i") ?: break
                requirements.add(Skill.all[index] to level)
            }
            return requirements
        }
    }
}

/**
 * Whether [this] player's max levels meet all [requirements]
 */
internal fun Player.meets(requirements: List<Pair<Skill, Int>>): Boolean {
    for ((skill, level) in requirements) {
        if (levels.getMax(skill) < level) {
            return false
        }
    }
    return true
}

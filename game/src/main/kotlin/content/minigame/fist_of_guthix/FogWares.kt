package content.minigame.fist_of_guthix

import content.skill.magic.spell.spell
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.ItemOption
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.discharge
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.replace
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.random

/**
 * Effects of the items sold in Reggie's shop: gloves that help with a skill until they run out of charges, gauntlets
 * that wear out on death, and robes with an effect while the complete, charged set is worn
 */
class FogWares : Script {

    init {
        for (gloves in SKILLING) {
            itemOption("Inspect", gloves, handler = ::inspect)
            itemOption("Inspect", gloves, "worn_equipment", handler = ::inspect)
        }
    }

    private fun inspect(player: Player, option: ItemOption) {
        val charges = option.item.charges(player)
        player.message("Your gloves have $charges ${"charge".plural(charges)} left.") // TODO proper message
    }

    companion object {
        const val FISHING_EXPERIENCE = 100.0
        private val HERBS = listOf("irit", "avantoe", "kwuarm", "cadantine")
        private val SKILLING = HERBS.map { "${it}_gloves" } + listOf(
            "swordfish_gloves",
            "shark_gloves",
            "dragon_slayer_gloves",
            "air_runecrafting_gloves",
            "water_runecrafting_gloves",
            "earth_runecrafting_gloves",
        )
        private val COMBAT_RUNES = listOf("blood_rune", "death_rune", "chaos_rune", "mind_rune")
        private val BINDING_SPELLS = setOf("bind", "snare", "entangle")
        private const val BINDING_ACCURACY = 1.1
        private val GAUNTLETS = listOf("bronze", "iron", "steel", "black", "mithril", "adamant", "rune", "dragon").map { "${it}_gauntlets" }

        /**
         * Uses up to [amount] charges of the [gloves] if [player] is wearing them
         * @return the number of charges used
         */
        fun use(player: Player, gloves: String, amount: Int = 1): Int {
            val slot = EquipSlot.Hands.index
            if (gloves !in SKILLING || player.equipped(EquipSlot.Hands).id != gloves) {
                return 0
            }
            val used = amount.coerceAtMost(player.equipment.charges(player, slot))
            if (used <= 0 || !player.equipment.discharge(player, slot, used)) {
                return 0
            }
            if (player.equipped(EquipSlot.Hands).isEmpty()) {
                // https://runescape.wiki/w/Air_runecrafting_gloves?oldid=4998771
                player.message("The charges in your gloves have been used up and they crumble to dust.")
            }
            return used
        }

        /**
         * Half of all herbs dropped are swapped for the herb of the gloves worn
         * https://www.2011.rs/kb/fist_of_guthix
         */
        fun replaceHerb(player: Player, npc: NPC, item: Item): Item {
            // Fever spiders only drop one type of herb
            if (!item.id.startsWith("grimy_") || npc.id == "fever_spider") {
                return item
            }
            val herb = player.equipped(EquipSlot.Hands).id.removeSuffix("_gloves")
            if (herb !in HERBS) {
                return item
            }
            val suffix = if (item.id.endsWith("_noted")) "_noted" else ""
            val drop = if (random.nextBoolean()) Item("grimy_$herb$suffix", item.amount) else item
            if (drop.id == "grimy_$herb$suffix") {
                use(player, "${herb}_gloves")
            }
            return drop
        }

        /**
         * Gauntlets lose their charge when dropped on death
         */
        fun wearOutGauntlets(player: Player) {
            wearOutGauntlets(player.inventory)
            wearOutGauntlets(player.equipment)
        }

        private fun wearOutGauntlets(inventory: Inventory) {
            for (index in inventory.items.indices) {
                val id = inventory[index].id
                if (id in GAUNTLETS) {
                    inventory.replace(index, id, inventory[index].def.getOrNull("degrade") ?: continue)
                }
            }
        }

        /**
         * Combat and battle robes have a chance of supplying one type of the combat runes a spell needs
         * https://runescape.wiki/w/Combat_robe_armour?oldid=5080189
         * https://runescape.wiki/w/Battle_robe_armour?oldid=5045760
         */
        fun supplyRunes(player: Player, required: MutableMap<String, Int>) {
            val rune = COMBAT_RUNES.firstOrNull { required.containsKey(it) } ?: return
            val chance = when {
                wearing(player, "battle_hood", "battle_robe_top", "battle_robe_bottom") -> 0.2
                wearing(player, "combat_hood", "combat_robe_top", "combat_robe_bottom") -> 0.075
                else -> return
            }
            if (random.nextDouble() >= chance) {
                return
            }
            required.remove(rune)
            player.message("Your spell draws some of its destructive power from your robes.", ChatType.Filter)
        }

        /**
         * Druidic mage robes make binding spells more likely to hit, though by how much was never published
         * https://runescape.wiki/w/Druidic_mage_robe_armour?oldid=4996170
         */
        fun bindingModifier(source: Character, type: String, rating: Int): Int {
            if (type != "magic" || source !is Player || source.spell !in BINDING_SPELLS || !wearing(source, "druidic_mage_hood", "druidic_mage_top", "druidic_mage_bottom")) {
                return rating
            }
            return (rating * BINDING_ACCURACY).toInt()
        }

        private fun wearing(player: Player, hood: String, top: String, bottom: String) = charged(player, EquipSlot.Hat, hood) && charged(player, EquipSlot.Chest, top) && charged(player, EquipSlot.Legs, bottom)

        private fun charged(player: Player, slot: EquipSlot, robe: String): Boolean {
            val id = player.equipped(slot).id
            return id.startsWith("${robe}_") && !id.endsWith("_0")
        }
    }
}

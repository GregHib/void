package content.skill.magic.book.modern

import content.skill.magic.spell.SpellRunes.removeItems
import net.pearx.kasechange.toSentenceCase
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.player.skill.level.Level.has
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.inv.transact.operation.ReplaceItem.replace

class EnchantJewellery : Script {
    private val pieces = listOf("ring", "necklace", "bracelet", "amulet")
    private val tablets = listOf("enchant_sapphire", "enchant_emerald", "enchant_ruby", "enchant_diamond", "enchant_dragonstn", "enchant_onyx")

    init {
        onItem("modern_spellbook:enchant_level_*") { item, id ->
            if (hasClock("action_delay")) {
                return@onItem
            }
            val spell = id.substringAfter(":")
            val product = find(item, spell)
            if (product == null) {
                message("This spell can only be cast on ${Tables.string("jewellery_enchant.$spell.type")} amulets, necklaces, rings and bracelets.")
                return@onItem
            }
            val level = Tables.int("jewellery_enchant.$spell.level")
            if (!has(Skill.Magic, level)) {
                return@onItem
            }
            start("action_delay", 1)
            inventory.transaction {
                removeItems(this@onItem, spell, message = false)
                replace(item.id, product)
            }
            when (inventory.transaction.error) {
                is TransactionError.Deficient -> {
                    // TODO proper messages - You do not have enough Cosmic Runes to cast this spell.
                    message("You do not have the required items to cast this spell.")
                    return@onItem
                }
                TransactionError.None -> {
                    effects(item, spell)
                    val xp = Tables.int("jewellery_enchant.$spell.xp") / 10.0
                    exp(Skill.Magic, xp)
                    if (spell == "enchant_level_1") {
                        set("absolutely_enchanting_task", true)
                    }
                }
                else -> return@onItem
            }
        }

        // Tablets are used on the jewellery, need no magic level and give no experience
        // https://runescape.wiki/w/Lvl-1_Enchant?oldid=3845274
        for ((index, tablet) in tablets.withIndex()) {
            val spell = "enchant_level_${index + 1}"
            val row = Rows.get("jewellery_enchant.$spell")
            val type = row.string("type")
            itemOnItem(tablet, pieces.joinToString(",") { row.itemPair(it).first }) { _, item, tabletSlot, slot ->
                val product = find(item, spell) ?: return@itemOnItem
                if (hasClock("action_delay")) {
                    return@itemOnItem
                }
                inventory.transaction {
                    remove(tabletSlot, tablet, 1)
                    replace(slot, item.id, product)
                }
                if (inventory.transaction.error != TransactionError.None) {
                    return@itemOnItem
                }
                start("action_delay", 1)
                effects(item, spell)
            }

            itemOption("Break", tablet) {
                // https://rsprox.net/download/2801
                message("You should use that tablet on a piece of ${type.toSentenceCase()} jewellery.")
            }
        }
    }

    private fun Player.effects(item: Item, spell: String) {
        val type = Tables.string("jewellery_enchant.$spell.type")
        if (item.id.endsWith("ring")) {
            gfx("enchant_ring")
            anim("enchant_ring")
            sound("enchant_${type}_ring")
            return
        }
        gfx(if (item.id.endsWith("bracelet")) "enchant_ring" else spell.replace("_level_", "_jewellery_"))
        anim(
            when (spell) {
                "enchant_level_1" -> "enchant_jewellery_1"
                "enchant_level_2" -> "enchant_jewellery_2"
                else -> "enchant_jewellery_3"
            },
        )
        sound("enchant_${type}_amulet")
    }

    private fun find(item: Item, spell: String): String? {
        val row = Rows.getOrNull("jewellery_enchant.$spell") ?: return null
        return pieces.map { row.itemPair(it) }.firstOrNull { it.first == item.id }?.second
    }
}

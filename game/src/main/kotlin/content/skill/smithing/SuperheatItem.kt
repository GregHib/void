package content.skill.smithing

import content.skill.magic.spell.SpellRunes.removeItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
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
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.remove

class SuperheatItem : Script {

    init {
        onItem("modern_spellbook:superheat_item") { item, _ ->
            superheat(this, item)
        }
    }

    companion object {
        /**
         * Smelts an ore with whatever it needs from the inventory, without runes when [free]
         */
        fun superheat(player: Player, item: Item, free: Boolean = false): Boolean {
            if (!item.id.endsWith("_ore")) {
                player.message("You need to cast superheat item on ore.")
                player.sound("superheat_fail")
                return false
            }
            var bar = item.id.replace("_ore", "_bar")
            if (bar == "iron_bar" && player.inventory.count("coal") >= 2) {
                bar = "steel_bar"
            }
            val row = Rows.getOrNull("bars.$bar") ?: return false
            if (!player.has(Skill.Smithing, row.int("level"), message = true)) {
                player.sound("superheat_fail")
                return false
            }
            val spell = "superheat_item"
            player.inventory.transaction {
                if (!free) {
                    removeItems(player, spell)
                }
                remove(Furnace.requiredOres(bar))
                add(bar)
            }
            if (player.inventory.transaction.error != TransactionError.None) {
                player.sound("superheat_fail")
                return false
            }
            player.sound("superheat_all")
            player.anim(spell)
            player.gfx(spell)
            player.exp(Skill.Magic, Tables.int("spells.$spell.xp") / 10.0)
            player.exp(Skill.Smithing, Furnace.goldXp(player, bar, row.int("xp") / 10.0))
            return true
        }
    }
}

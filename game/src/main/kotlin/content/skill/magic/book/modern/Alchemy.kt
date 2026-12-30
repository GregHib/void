package content.skill.magic.book.modern

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.entity.player.dialogue.type.choice
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.skill.magic.Magic
import content.skill.magic.spell.SpellRunes.removeItems
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.character.sound
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Alchemy : Script {
    init {
        onItem("modern_spellbook:*_level_alchemy,dungeoneering_spellbook:*_level_alchemy") { item, id ->
            cast(this, id.substringAfter(":"), item)
        }
    }

    companion object {
        /**
         * Turns an [item] into coins when it's allowed to be, without runes when [free]
         */
        suspend fun cast(player: Player, spell: String, item: Item, free: Boolean = false): Boolean {
            if (player.tile in Areas["mage_training_arena_alchemists_playground"]) {
                player.message("You can only alch items from the cupboards!")
                return false
            }
            if (item.def.contains("destroy")) {
                player.message("This spell can not be cast on this item.")
                return false
            }
            if (item.def.cost < player["alchemy_warning_limit", Settings["magic.alchemy.warningLimit", 25_000]]) {
                return alch(player, spell, item, free)
            }
            var cast = false
            player.choice("The item you are about to alch has a high value.") {
                option("I wish to continue.") {
                    cast = alch(player, spell, item, free)
                }
                option("I do not want to alch this item.")
            }
            return cast
        }

        private fun alch(player: Player, spell: String, item: Item, free: Boolean): Boolean {
            if (!free) {
                player.tab(Tab.Inventory)
            }
            val coins = (item.def.cost * if (spell == "high_level_alchemy") 0.6 else 0.4).toInt()
            if (player.hasClock("action_delay")) {
                return false
            }
            player.inventory.transaction {
                if (!free) {
                    removeItems(player, spell)
                }
                remove(item.id)
                add(if (player.inDungeoneering) "rusty_coins" else "coins", coins)
            }
            when (player.inventory.transaction.error) {
                is TransactionError.Deficient -> return false
                is TransactionError.Full -> {
                    player.inventoryFull("room in your inventory")
                    return false
                }
                TransactionError.Invalid -> return false
                TransactionError.None -> {
                    player.start("action_delay", 3)
                    if (spell == "high_level_alchemy" && item.id.startsWith("magic_shortbow") && player.tile in Areas["seers_village_bank"]) {
                        player["alch_aholic_task"] = true
                    }
                    AuditLog.event(player, "alched", item, coins, spell == "high_level_alchemy", player.tile)
                    val row = Rows.get("spells.$spell")
                    player.anim(Magic.animation(player, row))
                    player.gfx(Magic.graphic(player, row))
                    player.sound(spell)
                    player.exp(Skill.Magic, row.int("xp") / 10.0)
                    if (!free) {
                        player.tab(Tab.MagicSpellbook)
                    }
                }
            }
            return true
        }
    }
}

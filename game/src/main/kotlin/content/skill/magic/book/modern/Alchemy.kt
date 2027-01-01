package content.skill.magic.book.modern

import content.area.wilderness.daemonheim.DungeoneeringParty.Companion.inDungeoneering
import content.entity.player.dialogue.type.choice
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.minigame.stealing_creation.StealingCreation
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
            if (tile in Areas["mage_training_arena_alchemists_playground"]) {
                message("You can only alch items from the cupboards!")
                return@onItem
            }
            if (StealingCreation.controller(this) != null) {
                message("The atmosphere of this place seems to prevent you from casting the spell.")
                return@onItem
            }
            if (item.id.startsWith("sacred_clay_")) {
                message("Alchemy spells have no effect on sacred clay.")
                return@onItem
            }
            if (item.def.contains("destroy")) {
                message("This spell can not be cast on this item.")
                return@onItem
            }
            val spell = id.substringAfter(":")
            if (item.def.cost >= get("alchemy_warning_limit", Settings["magic.alchemy.warningLimit", 25_000])) {
                choice("The item you are about to alch has a high value.") {
                    option("I wish to continue.") {
                        alch(this, spell, item)
                    }
                    option("I do not want to alch this item.")
                }
                return@onItem
            }
            alch(this, spell, item)
        }
    }

    private fun alch(player: Player, spell: String, item: Item) {
        player.tab(Tab.Inventory)
        val coins = (item.def.cost * if (spell == "high_level_alchemy") 0.6 else 0.4).toInt()
        if (player.hasClock("action_delay")) {
            return
        }
        player.inventory.transaction {
            removeItems(player, spell)
            remove(item.id)
            add(if (player.inDungeoneering) "rusty_coins" else "coins", coins)
        }
        when (player.inventory.transaction.error) {
            is TransactionError.Deficient -> return
            is TransactionError.Full -> player.inventoryFull("room in your inventory")
            TransactionError.Invalid -> return
            TransactionError.None -> {
                player.start("action_delay", 3)
                AuditLog.event(player, "alched", item, coins, spell == "high_level_alchemy", player.tile)
                val row = Rows.get("spells.$spell")
                player.anim(Magic.animation(player, row))
                player.gfx(Magic.graphic(player, row))
                player.sound(spell)
                player.exp(Skill.Magic, row.int("xp") / 10.0)
                player.tab(Tab.MagicSpellbook)
            }
        }
    }
}

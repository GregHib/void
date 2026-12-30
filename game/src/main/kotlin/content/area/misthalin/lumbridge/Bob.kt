package content.area.misthalin.lumbridge

import content.entity.npc.shop.openShop
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.player
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Bob : Script {

    init {
        npcOperate("Talk-to", "bob") {
            choice {
                option("Give me a quest!") {
                    npc<Neutral>("Sorry I don't have any quests for you at the moment.")
                }
                option<Quiz>("I'd like to trade.") {
                    npc<Happy>("Great! I buy and sell pickaxes and hatchets. There are plenty to choose from, and I've some free samples too. Take your pick... or hatchet.")
                    openShop("bobs_brilliant_axes")
                }
                option<Sad>("Can you repair my items for me?") {
                    npc<Quiz>("Of course I can, though the material may cost you. Just hand me the item and I'll have a look.")
                }
            }
        }

        itemOnNPCOperate("*", "bob") { (_, item, slot) ->
            val repaired = Tables.itemOrNull("repairable_items.${item.id}.repaired")
            if (repaired == null) {
                npc<Quiz>("Sorry friend, but I can't do anything with that.")
                return@itemOnNPCOperate
            }
            val cost = repairPrice(item)
            npc<Neutral>("That'll cost you $cost gold coins to fix, are you sure?")
            choice {
                option("Yes I'm sure!") {
                    val repaired = inventory.transaction {
                        remove("coins", cost)
                        clear(slot)
                        add(repaired)
                    }
                    if (repaired) {
                        npc<Happy>("There you go. It's a pleasure doing business with you!")
                    } else {
                        player<Sad>("Oh dear, I don't seem to have enough money.")
                    }
                }
                option("On second thoughts, no thanks.")
            }
        }
    }

    companion object {
        /**
         * Coins to repair [item] based on how far it has degraded, each [smithing] level takes half a percent off.
         * https://runescape.wiki/w/Barrows_equipment?oldid=3807554
         */
        fun Player.repairPrice(item: Item, smithing: Int = 0): Int {
            val full = Tables.int("repairable_items.${item.id}.price").toLong()
            // Barrows equipment degrades in quarters named by the condition they start at, each with its own charges
            val quarters = (item.id.substringAfterLast("_").toIntOrNull() ?: 0) / 25
            val charges = item.def["charges", 1]
            val condition = if (quarters == 0) 0 else item.charges(this) + charges * (quarters - 1)
            val price = full * (charges * 4 - condition) * (200 - smithing) / (charges * 4 * 200)
            return price.toInt().coerceAtLeast(1)
        }
    }
}

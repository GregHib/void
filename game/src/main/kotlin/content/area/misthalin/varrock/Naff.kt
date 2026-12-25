package content.area.misthalin.varrock

import content.achievement.dailyPerkUsed
import content.achievement.hasTaskReward
import content.achievement.useDailyPerk
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Naff : Script {

    init {
        npcOperate("Talk-to", "naff") {
            npc<Happy>("Hello! Would you like to buy some battlestaves?") // TODO proper message
            choice {
                option<Happy>("Yes, please.") {
                    buy()
                }
                option<Neutral>("No, thank you.")
            }
        }

        npcOperate("Buy-battlestaves", "naff") {
            buy()
        }
    }

    /**
     * Sells 8 battlestaves a day, or more depending on the player's Varrock tasks
     */
    private suspend fun Player.buy() {
        val limit = when {
            hasTaskReward("varrock_elite") -> 80
            hasTaskReward("varrock_hard") -> 64
            hasTaskReward("varrock_medium") -> 32
            hasTaskReward("varrock_easy") -> 16
            else -> 8
        }
        val stock = limit - dailyPerkUsed("naff_battlestaves")
        if (stock <= 0) {
            npc<Sad>("I've sold you all I can for today. Come back tomorrow!") // TODO proper message
            return
        }
        val price = ItemDefinitions.get("battlestaff").cost
        npc<Happy>("I can sell you $stock more today, for $price coins each.") // TODO proper message
        val amount = intEntry("How many would you like to buy?").coerceIn(0, stock)
        if (amount == 0) {
            return
        }
        inventory.transaction {
            remove("coins", price * amount)
            add("battlestaff_noted", amount)
        }
        if (inventory.transaction.error != TransactionError.None) {
            npc<Sad>("You'll need enough coins, and somewhere to put them.") // TODO proper message
            return
        }
        useDailyPerk("naff_battlestaves", limit, amount)
        npc<Happy>("Thanks!") // TODO proper message
    }
}

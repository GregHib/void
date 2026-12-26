package content.area.misthalin.draynor_village

import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.Sad
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.npc
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove

class Morgan : Script {

    init {
        npcOperate("Talk-to", "morgan") {
            npc<Neutral>("Hello there.") // TODO proper message, Vampire Slayer
            choice {
                option<Quiz>("Would you like to buy some clay rings?") {
                    // TODO proper message
                    sellRings()
                }
                option<Neutral>("Goodbye.")
            }
        }

        npcOperate("Sell-rings", "morgan") {
            sellRings()
        }
    }

    // Price: "Clay ring" page of the RuneScape Wiki, January 2011
    private suspend fun Player.sellRings() {
        val count = inventory.count("clay_ring")
        if (count == 0) {
            npc<Sad>("You don't seem to have any clay rings that I can buy.") // TODO proper message
            return
        }
        val sold = inventory.transaction {
            remove("clay_ring", count)
            add("coins", count * RING_PRICE)
        }
        if (!sold) {
            return
        }
        set("morgan_the_merrier_task", true)
        npc<Happy>("Thank you. Here are your coins.") // TODO proper message
    }

    private companion object {
        const val RING_PRICE = 10
    }
}

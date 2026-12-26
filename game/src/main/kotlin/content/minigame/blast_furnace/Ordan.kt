package content.minigame.blast_furnace

import content.entity.effect.transform
import content.entity.npc.shop.openShop
import content.entity.player.bank.noted
import content.entity.player.dialogue.Angry
import content.entity.player.dialogue.Happy
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.Quiz
import content.entity.player.dialogue.type.choice
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.npc
import content.entity.player.dialogue.type.statement
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.dialogue.talkWith
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.PauseMode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.RemoveItem.remove
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.random

/**
 * Sells ore, turns ore notes into ore for a fee and takes deliveries from the dwarven miners.
 * https://oldschool.runescape.wiki/w/Transcript:Ordan
 */
class Ordan : Script {

    init {
        npcOperate("Talk-to", "ordan") {
            npc<Quiz>("Are you here to smith? Do you want to buy some ore?")
            choice {
                option("Yes please.") {
                    openShop("ore_seller")
                }
                option<Neutral>("No thanks.") {
                    npc<Angry>("Well don't waste my time then!")
                }
            }
        }

        itemOnNPCOperate("*_ore_noted,coal_noted", "ordan") { (target, item) ->
            talkWith(target)
            unnote(item, target)
        }

        npcSpawn("ordan") {
            softTimers.start("ore_delivery")
        }

        npcTimerStart("ore_delivery") { DELIVERY_TICKS }

        npcTimerTick("ore_delivery") {
            val area = Areas["blast_furnace"]
            // Only for show, since https://runescape.wiki/w/Ordan?oldid=3562301 what's delivered isn't added to anyone's shop
            if (Players.any { it.tile in area }) {
                deliver(this)
            }
            Timer.CONTINUE
        }
    }

    private suspend fun Player.unnote(note: Item, ordan: NPC) {
        val ore = note.noted?.id ?: return
        val cost = Tables.intOrNull("blast_furnace_ores.$ore.unnote") ?: 0
        if (cost == 0) {
            npc<Neutral>("I only un-note the ores that I sell.") // TODO proper message
            return
        }
        // TODO proper dialogue
        var amount = 0
        choice("How many would you like to un-note?") {
            option("1") { amount = 1 }
            option("5") { amount = 5 }
            option("10") { amount = 10 }
            option("X") { amount = intEntry("Enter amount:") }
        }
        amount = amount.coerceAtMost(inventory.count(note.id))
        if (amount <= 0) {
            return
        }
        val price = (amount.toLong() * cost / 10).toInt()
        npc<Happy>("I can un-note those for $price gold pieces, is that okay?")
        choice {
            option<Happy>("It's a deal.") {
                inventory.transaction {
                    remove("coins", price)
                    remove(note.id, amount)
                    add(ore, amount)
                }
                when (inventory.transaction.error) {
                    TransactionError.None -> AuditLog.event(this, "unnoted", ordan, ore, amount, price)
                    is TransactionError.Full -> npc<Neutral>("You don't have enough room in your inventory for that number of un-noted items. Clear some space and try again.")
                    else -> statement("You do not have enough coins to un-note that many.")
                }
            }
            option<Neutral>("No, that's too expensive.")
        }
    }

    /**
     * A miner carries a load of ore in from the stairs, hands it over and leaves again.
     * Route, lines and timings are from https://rsprox.net/ recording 1757
     */
    private fun deliver(ordan: NPC) {
        val row = Tables.get("blast_furnace_miners").rows().random(random)
        val ore = Tables.get("blast_furnace_ores").rows().filter { it.int("unnote") > 0 }.random(random)
        val amount = random.nextInt(20, 41)
        val load = if (ore.rowId == "coal") "pieces of coal" else "ores of ${ore.string("name")}"
        val miner = NPCs.add(row.npc("loaded"), Tile(1939, 4959), Direction.NORTH)
        miner.mode = PauseMode
        miner.queue("ore_delivery") {
            walk(listOf(Tile(1939, 4961), Tile(1936, 4961), Tile(1936, 4965)))
            delay(4)
            say("Here, $amount $load.")
            delay(3)
            ordan.say("Thanks, I'll send them to storage.")
            transform(row.npc("unloaded"))
            walk(listOf(Tile(1936, 4961), Tile(1940, 4961), Tile(1940, 4958)))
            delay(3)
            NPCs.remove(this)
        }
    }

    private suspend fun NPC.walk(route: List<Tile>) {
        for (tile in route) {
            walkToDelay(tile)
        }
        mode = PauseMode
    }

    companion object {
        private const val DELIVERY_TICKS = 34
    }
}

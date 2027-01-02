package content.minigame.conquest

import content.entity.player.dialogue.type.intEntry
import content.minigame.duel_arena.DuelArena
import content.minigame.duel_arena.DuelArena.Companion.duelReturnItems
import content.social.trade.calculateValue
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.restrict.ItemRestrictionRule
import world.gregs.voidps.engine.inv.transact.operation.AddItem.add
import world.gregs.voidps.engine.inv.transact.operation.AddItemLimit.addToLimit
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.engine.inv.transact.operation.RemoveItemLimit.removeToLimit

/**
 * Stakes of a staked Conquest: each player may offer items worth up to [MAX_VALUE] coins, the winner takes both.
 * Items are offered from the Duel Arena's staking inventory tab, which side tab Conquest used is unknown.
 */
class ConquestStake : Script {

    private val stakeRestriction = object : ItemRestrictionRule {
        override fun restricted(id: String): Boolean {
            val def = ItemDefinitions.get(id)
            return def.lendTemplateId != -1 || def.dummyItem != 0 || !def["tradeable", true]
        }
    }

    init {
        playerSpawn {
            conquestStake.itemRule = stakeRestriction
            // A stake left behind by a logout or crash
            if (!conquestStake.isEmpty()) {
                returnStake(conquestStake)
            }
        }

        interfaceOption(id = "duel2_side:offer") { (item, _, option) ->
            if (!staking()) {
                return@interfaceOption
            }
            val amount = when (option) {
                "Stake-1" -> 1
                "Stake-5" -> 5
                "Stake-10" -> 10
                "Stake-All" -> Int.MAX_VALUE
                "Stake-X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            offer(item.id, amount)
        }

        interfaceOption(id = "conquest_stake_options:offer") { (item, itemSlot, option) ->
            val amount = when (option) {
                "Remove 1" -> 1
                "Remove 5" -> 5
                "Remove 10" -> 10
                "Remove All" -> conquestStake.count(item.id)
                "Remove X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            remove(item.id, itemSlot, amount)
        }

        // Mirror the stake to the opponent's secondary container and reset any accepts
        slotChanged("conquest_stake") { change ->
            val match = conquestMatch ?: return@slotChanged
            if (match.stage != ConquestMatch.Stage.Options) {
                return@slotChanged
            }
            val opponent = match.opponent(this)
            opponent.otherConquestStake.transaction { set(change.index, change.item, change.from, change.fromIndex) }
            ConquestChallenge.resetAccept(match)
            sendValues(match)
        }
    }

    private fun Player.staking(): Boolean {
        val match = conquestMatch ?: return false
        return match.staked && match.stage == ConquestMatch.Stage.Options
    }

    private fun Player.offer(id: String, amount: Int) {
        if (!staking() || amount < 1) {
            return
        }
        val cost = ItemDefinitions.get(id).cost
        val room = MAX_VALUE - conquestStake.calculateValue()
        val limit = if (cost <= 0) amount.toLong() else (room / cost).coerceAtMost(amount.toLong())
        if (limit < 1) {
            message("Your stake can't be worth more than 240,000 coins.") // Guessed wording
            return
        }
        val offered = inventory.transaction {
            val added = removeToLimit(id, limit.toInt())
            val transaction = link(conquestStake)
            transaction.add(id, added)
        }
        if (!offered) {
            message("That item cannot be staked.")
        }
    }

    private fun Player.remove(id: String, slot: Int, amount: Int) {
        if (!staking() || amount < 1) {
            return
        }
        conquestStake.transaction {
            val added = link(this@remove.inventory).addToLimit(id, amount)
            if (!inventory.stackable(id) && added == 1) {
                clear(slot)
            } else {
                removeToLimit(id, added)
            }
        }
    }

    companion object {
        private const val MAX_VALUE = 240_000L

        fun sendValues(match: ConquestMatch) {
            for (player in match.players) {
                val own = player.conquestStake.calculateValue()
                val other = match.opponent(player).conquestStake.calculateValue()
                player.interfaces.sendText("conquest_stake_options", "value", "Value: ${"%,d".format(own)}")
                player.interfaces.sendText("conquest_stake_options", "other_value", "Value: ${"%,d".format(other)}")
                player.interfaces.sendText(
                    "conquest_stake_options",
                    "status",
                    "If you are victorious, you will receive a stake worth ${"%,d".format(other)} coins.<br>If you are defeated, your opponent will receive a stake worth ${"%,d".format(own)} coins.",
                )
            }
        }

        /**
         * Moves a stake to the player's inventory, or their bank when it's full
         */
        fun Player.returnStake(stake: Inventory) {
            duelReturnItems(stake, "Some of the staked items have been sent to your bank.") // Guessed wording
        }

        /**
         * Gives both stakes to the [winner], or each back to its owner when there isn't one
         */
        fun settle(match: ConquestMatch, winner: Player?) {
            for (player in match.players) {
                (winner ?: player).returnStake(player.conquestStake)
                player.otherConquestStake.clear()
            }
            DuelArena.save(match.challenger, match.challenged)
        }
    }
}

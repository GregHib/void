package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.social.trade.exchange.GrandExchange
import world.gregs.voidps.cache.definition.data.EnumDefinition
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit

/**
 * Spoils of War (interface 848): three of the five stacks an officer offers for reward credits.
 * The client draws the items of the enum in varc 875 with the amounts in varcs 876-880 (clientscript 2521) and the
 * radio buttons from varbits 6375-6379.
 * Each stack is worth a third of the price at Grand Exchange guide prices
 * https://runescape.wiki/w/Mobilising_Armies/Rewards?oldid=3858186
 */
class SpoilsOfWar(private val exchange: GrandExchange) : Script {

    init {
        interfaceOpened("mobilising_armies_reward_spoils") { id ->
            val officer: String = get("mobilising_armies_officer") ?: return@interfaceOpened
            val cost = Tables.int("mobilising_armies_officers.$officer.spoils_cost")
            val spoils = spoils(officer)
            set("mobilising_armies_shop_enum", spoils.id)
            for (slot in 0 until 5) {
                set("mobilising_armies_spoils_amount_${slot + 1}", amount(cost, spoils.int(slot)))
                clear("mobilising_armies_spoils_${slot + 1}")
            }
            interfaces.sendText(id, "glory_points", get("mobilising_armies_reward_credits", 0).toDigitGroupString())
            interfaces.sendText(id, "cost_glory", cost.toDigitGroupString())
            interfaceOptions.unlockAll(id, "spoils", 0 until 5)
            softTimers.start("mobilising_armies_spoils_load")
        }

        timerStart("mobilising_armies_spoils_load") { 1 }

        timerTick("mobilising_armies_spoils_load") {
            // The client applies variable changes after scripts, so the script that reads them follows a tick later
            sendScript("mobilising_armies_spoils_load")
            Timer.CANCEL
        }

        interfaceOption("Select", "mobilising_armies_reward_spoils:radio*") {
            toggle("mobilising_armies_spoils_${it.component.removePrefix("radio")}")
        }

        interfaceOption("Select", "mobilising_armies_reward_spoils:spoils") {
            if (it.itemSlot in 0 until 5) {
                toggle("mobilising_armies_spoils_${it.itemSlot + 1}")
            }
        }

        interfaceOption("Examine", "mobilising_armies_reward_spoils:spoils") {
            if (it.itemSlot !in 0 until 5) {
                return@interfaceOption
            }
            message(ItemDefinitions.get(unnoted(EnumDefinitions.get(get("mobilising_armies_shop_enum", 0)).int(it.itemSlot))).getOrNull("examine") ?: return@interfaceOption)
        }

        interfaceOption("Buy spoils", "mobilising_armies_reward_spoils:buy_button") {
            buy()
        }
    }

    /**
     * The set of five an [officer] has on offer
     */
    private fun Player.spoils(officer: String): EnumDefinition {
        val sets = Tables.stringList("mobilising_armies_officers.$officer.spoils")
        // TODO estimate: how a set is chosen is unknown, each player is offered a different one each day
        val day = TimeUnit.SECONDS.toDays(epochSeconds().toLong()).toInt()
        return EnumDefinitions.get(sets[Math.floorMod(accountName.hashCode() + day, sets.size)])
    }

    private fun unnoted(item: Int): String {
        val definition = ItemDefinitions.get(item)
        if (definition.notedTemplateId == -1) {
            return definition.stringId
        }
        return ItemDefinitions.get(definition.noteId).stringId
    }

    private fun amount(cost: Int, item: Int): Int = (cost / 3 / exchange.history.marketPrice(unnoted(item)).coerceAtLeast(1)).coerceAtLeast(1)

    private fun Player.buy() {
        val officer: String = get("mobilising_armies_officer") ?: return
        val picked = (0 until 5).filter { get("mobilising_armies_spoils_${it + 1}", false) }
        if (picked.size != 3) {
            message("You must select three spoils of war.")
            return
        }
        val cost = Tables.int("mobilising_armies_officers.$officer.spoils_cost")
        if (get("mobilising_armies_reward_credits", 0) < cost) {
            message("You don't have enough reward credits to buy those spoils.") // TODO proper message
            return
        }
        dec("mobilising_armies_reward_credits", cost)
        // The set the amounts are for, the day may have changed since the screen opened
        val spoils = EnumDefinitions.get(get("mobilising_armies_shop_enum", 0))
        for (slot in picked) {
            give(spoils.int(slot), get("mobilising_armies_spoils_amount_${slot + 1}", 1))
            clear("mobilising_armies_spoils_${slot + 1}")
        }
        interfaces.sendText("mobilising_armies_reward_spoils", "glory_points", get("mobilising_armies_reward_credits", 0).toDigitGroupString())
        message("You exchange your reward credits for spoils of war.") // TODO proper message
    }

    /**
     * Spoils are handed over as notes where the item has one, and go to the bank or the floor if they can't be carried
     */
    private fun Player.give(item: Int, amount: Int) {
        val id = ItemDefinitions.get(item).stringId
        if (inventory.add(id, amount)) {
            return
        }
        if (bank.add(unnoted(item), amount)) {
            message("The ${ItemDefinitions.get(item).name.lowercase()} has been sent to your bank.") // TODO proper message
            return
        }
        FloorItems.add(tile, id, amount, revealTicks = 100, disappearTicks = 200, owner = this)
    }
}

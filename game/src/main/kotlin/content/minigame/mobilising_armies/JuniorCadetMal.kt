package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.dialogue.type.intEntry
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import content.social.trade.exchange.GrandExchange
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.Inventory
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.moveAll
import world.gregs.voidps.engine.inv.sendInventory
import world.gregs.voidps.engine.inv.transact.TransactionError
import world.gregs.voidps.engine.inv.transact.operation.MoveItemLimit.moveToLimit
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Junior Cadet Mal exchanges commodities for investment credits (interface 862), lists the commodities he accepts (860)
 * and offers extra lessons (854).
 */
class JuniorCadetMal(private val exchange: GrandExchange) : Script {

    init {
        // His options appear one by one as his tutorial goes on, see [MobilisingArmiesTutorial] for Talk-to
        npcOperate("Invest", "junior_cadet_mal*") {
            if (get("mobilising_armies_tutorial", 0) >= MobilisingArmiesTutorial.SQUADS) {
                open("mobilising_armies_invest")
            }
        }

        npcOperate("Commodities", "junior_cadet_mal*") {
            if (get("mobilising_armies_tutorial", 0) >= MobilisingArmiesTutorial.COMMODITY) {
                open("mobilising_armies_commodities")
            }
        }

        npcOperate("Training", "junior_cadet_mal*") {
            if (get("mobilising_armies_tutorial", 0) >= MobilisingArmiesTutorial.FINISHED) {
                open("mobilising_armies_tutorial")
            }
        }

        interfaceOpened("mobilising_armies_tutorial_invest") { id ->
            showWanted(id, "mobilising_armies_tutorial_wanted_items")
        }

        interfaceOpened("mobilising_armies_commodities") {
            // The client marks the commodities it finds in its copies of the bank and inventory
            sendInventory(bank)
            sendInventory(inventory)
        }

        interfaceOption("Search", "mobilising_armies_commodities:search") {
            open("grand_exchange_item_dialog")
            // After opening: a search already open is closed first, which clears it
            set("item_search", "mobilising_armies_commodities")
            sendScript("item_dialogue_reset", "Mobilising Armies Commodities Search")
        }

        continueItemDialogue("mobilising_armies_commodities") { item ->
            clear("item_search")
            val definition = ItemDefinitions.getOrNull(item) ?: return@continueItemDialogue
            if (commodity(Item(item))) {
                message("The item: ${definition.name} <col=00ff00>can</col> be exchanged for investment credit.")
            } else {
                message("The item: ${definition.name} <col=ff0000>cannot</col> be exchanged for investment credit.")
            }
        }

        interfaceClosed("grand_exchange_item_dialog") {
            clear("item_search")
        }

        interfaceOpened("mobilising_armies_invest") { id ->
            interfaceOptions.send(id, "offer")
            interfaceOptions.unlockAll(id, "offer", 0 until 10)
            showWanted(id, "mobilising_armies_wanted_items")
            set("mobilising_armies_offer_value", 0)
            sendCredits()
            open("mobilising_armies_invest_side")
        }

        interfaceClosed("mobilising_armies_invest") {
            close("mobilising_armies_invest_side")
            offer.moveAll(inventory)
        }

        interfaceOpened("mobilising_armies_invest_side") { id ->
            tab(Tab.Inventory)
            interfaceOptions.send(id, "items")
            interfaceOptions.unlockAll(id, "items", 0 until 28)
            sendInventory(inventory)
        }

        interfaceClosed("mobilising_armies_invest_side") {
            open("inventory")
        }

        interfaceOption(id = "mobilising_armies_invest_side:items") { (item, _, option) ->
            val amount = when (option) {
                "Offer" -> 1
                "Offer-5" -> 5
                "Offer-10" -> 10
                "Offer-All" -> inventory.count(item.id)
                "Offer-X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            offer(item, amount)
        }

        interfaceOption(id = "mobilising_armies_invest:offer") { (item, _, option) ->
            val amount = when (option) {
                "Remove" -> 1
                "Remove-5" -> 5
                "Remove-10" -> 10
                "Remove-All" -> offer.count(item.id)
                "Remove-X" -> intEntry("Enter amount:")
                else -> return@interfaceOption
            }
            offer.transaction {
                moveToLimit(item.id, amount, this@interfaceOption.inventory)
            }
        }

        inventoryUpdated("mobilising_armies_offer") { _, _ ->
            set("mobilising_armies_offer_value", offerValue())
        }

        interfaceOption("Exchange", "mobilising_armies_invest:exchange") {
            val value = offerValue()
            if (value == 0) {
                message("You haven't offered any commodities.") // TODO proper message
                return@interfaceOption
            }
            interfaces.sendText(it.id, "confirm_offer_value", value.toDigitGroupString())
            interfaces.sendText(it.id, "confirm_credits", get("mobilising_armies_investment_credits", 0).toDigitGroupString())
            interfaces.sendVisibility(it.id, "confirm_layer", true)
        }

        interfaceOption("Cancel", "mobilising_armies_invest:confirm_cancel") {
            interfaces.sendVisibility(it.id, "confirm_layer", false)
        }

        interfaceOption("Exchange", "mobilising_armies_invest:confirm_exchange") {
            interfaces.sendVisibility(it.id, "confirm_layer", false)
            exchange()
        }
    }

    private val Player.offer: Inventory
        get() = inventories.inventory("mobilising_armies_offer")

    private fun Player.sendCredits() {
        interfaces.sendText("mobilising_armies_invest", "credits", get("mobilising_armies_investment_credits", 0).toDigitGroupString())
    }

    /**
     * The "Wanted items" row: six commodities with their price in coins, "You'll find lots of these on the Grand Exchange"
     * TODO estimate: which six are shown is unknown, here six commodities with a guide price are picked each day
     */
    private fun Player.showWanted(id: String, script: String) {
        val day = TimeUnit.SECONDS.toDays(epochSeconds().toLong())
        val wanted = (EnumDefinitions.get("mobilising_armies_commodities").map ?: return).values
            .map { ItemDefinitions.get(it as Int) }
            .filter { it.contains("price") }
            .sortedBy { it.id }
            .shuffled(Random(day))
            .take(WANTED)
        if (wanted.size < WANTED) {
            interfaces.sendVisibility(id, if (id == "mobilising_armies_invest") "wanted_items" else "specials", false)
            return
        }
        sendScript(script, *wanted.map { it.id }.toTypedArray())
        for ((index, definition) in wanted.withIndex()) {
            interfaces.sendText(id, "item_price${index + 1}", "${value(Item(definition.stringId)).toDigitGroupString()} gp")
        }
    }

    private fun Player.offer(item: Item, amount: Int) {
        if (!commodity(item)) {
            message("Junior Cadet Mal isn't interested in that item.") // TODO proper message
            return
        }
        inventory.transaction {
            moveToLimit(item.id, amount, offer)
        }
        if (inventory.transaction.error is TransactionError.Full) {
            message("You can only offer ten different commodities at once.") // TODO proper message
        }
    }

    private fun Player.exchange() {
        val value = offerValue()
        if (value == 0) {
            return
        }
        val credits = get("mobilising_armies_investment_credits", 0)
        val limit = Tables.int("mobilising_armies_costs.investment_limit.amount")
        // TODO estimate: an exchange that would pass the limit is refused, it could have been capped instead
        if (credits + value > limit) {
            message("You can't have more than ${limit.toDigitGroupString()} investment credits.") // TODO proper message
            return
        }
        if (!offer.clear()) {
            return
        }
        set("mobilising_armies_investment_credits", credits + value)
        sendCredits()
        message("You have exchanged the items for investment credits.")
    }

    private fun Player.offerValue(): Int {
        var total = 0L
        for (item in offer.items) {
            if (item.isEmpty()) {
                continue
            }
            total += value(item).toLong() * item.amount
        }
        return total.coerceAtMost(MAX_OFFER).toInt()
    }

    private fun unnoted(item: Item): Item = if (item.isNote) item.noted ?: item else item

    /**
     * "Prices are based on Grand Exchange values." (interface 862): the item's guide price, which the dearer items listed in
     * https://runescape.wiki/w/Mobilising_Armies/Investments?oldid=3902035 were worth (rune chainbody 29,735).
     * TODO estimate: items without a guide price are worth 30% of their value plus one, which fits the cheap items in that list
     */
    private fun value(item: Item): Int {
        val definition = unnoted(item).def
        return if (definition.contains("price")) exchange.history.marketPrice(definition.stringId) else definition.cost * 3 / 10 + 1
    }

    companion object {
        /**
         * Only items in the client's commodity list (enum 1939, looked up by item through enum 1941) are accepted, noted or not
         */
        internal fun commodity(item: Item) = EnumDefinitions.intOrNull("mobilising_armies_commodity_index", (if (item.isNote) item.noted ?: item else item).def.id) != null

        // The offered value's varbit is 20 bits wide
        private const val MAX_OFFER = 1_048_575L
        private const val WANTED = 6
    }
}

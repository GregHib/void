package content.minigame.mobilising_armies

import content.entity.player.bank.bank
import content.entity.player.bank.isNote
import content.entity.player.bank.noted
import content.entity.player.dialogue.Neutral
import content.entity.player.dialogue.type.intEntry
import content.entity.player.dialogue.type.npc
import content.entity.player.modal.Tab
import content.entity.player.modal.tab
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.toDigitGroupString
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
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

/**
 * Junior Cadet Mal exchanges commodities for investment credits (interface 862), lists the commodities he accepts (860)
 * and offers extra lessons (854).
 */
class JuniorCadetMal : Script {

    init {
        npcOperate("Talk-to", "junior_cadet_mal*") {
            // TODO tutorial
            npc<Neutral>("Welcome to the command centre. Bring me commodities and I'll exchange them for investment credits.") // TODO proper message
        }

        npcOperate("Invest", "junior_cadet_mal*") {
            open("mobilising_armies_invest")
        }

        npcOperate("Commodities", "junior_cadet_mal*") {
            open("mobilising_armies_commodities")
        }

        npcOperate("Training", "junior_cadet_mal*") {
            open("mobilising_armies_tutorial")
        }

        interfaceOption("Select", "mobilising_armies_tutorial:*") {
            // TODO tutorial: extra lessons (rewards, extra information, Siege, Hoard, Rescue)
            message("That lesson is not available yet.") // TODO proper message
        }

        interfaceOpened("mobilising_armies_commodities") {
            // The client marks the commodities it finds in its copies of the bank and inventory
            sendInventory(bank)
            sendInventory(inventory)
        }

        interfaceOpened("mobilising_armies_invest") { id ->
            interfaceOptions.send(id, "offer")
            interfaceOptions.unlockAll(id, "offer", 0 until 10)
            // TODO wanted items: which six items are wanted and the bonus they give is unknown
            interfaces.sendVisibility(id, "wanted_items", false)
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
     * Only items in the client's commodity list (enum 1939, looked up by item through enum 1941) are accepted, noted or not
     */
    private fun commodity(item: Item) = EnumDefinitions.intOrNull("mobilising_armies_commodity_index", unnoted(item).def.id) != null

    /**
     * "Prices are based on selling to general stores" (interface 862): 30% of the item's value plus one, which fits 25 of
     * the 34 credit values listed in https://runescape.wiki/w/Mobilising_Armies/Investments?oldid=3902035
     */
    private fun value(item: Item) = unnoted(item).def.cost * 3 / 10 + 1

    companion object {
        // The offered value's varbit is 20 bits wide
        private const val MAX_OFFER = 1_048_575L
    }
}

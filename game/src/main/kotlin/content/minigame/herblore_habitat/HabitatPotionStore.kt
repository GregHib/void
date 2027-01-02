package content.minigame.herblore_habitat

import content.entity.player.dialogue.type.intEntry
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.close
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.inventoryFull
import world.gregs.voidps.engine.inv.addToLimit
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.removeToLimit

/**
 * The habitat's leprechaun looks after juju potions of three doses
 * https://runescape.wiki/w/Juju_hunter_potion?oldid=3559594
 */
class HabitatPotionStore : Script {

    init {
        interfaceOpened("habitat_potion_store") {
            open("habitat_potion_store_side")
        }

        interfaceClosed("habitat_potion_store") {
            close("habitat_potion_store_side")
        }

        interfaceOption("*", "habitat_potion_store:*") {
            remove(it.component, amount(it.option) ?: return@interfaceOption)
        }

        interfaceOption("*", "habitat_potion_store_side:*") {
            store(it.component, amount(it.option) ?: return@interfaceOption)
        }
    }

    private suspend fun Player.amount(option: String): Int? = when (option.substringAfter("-")) {
        "1" -> 1
        "5" -> 5
        "All" -> MAXIMUM
        "X" -> intEntry("Enter amount:")
        else -> null
    }

    private fun Player.remove(potion: String, amount: Int) {
        val stored = get("habitat_store_$potion", 0)
        if (stored == 0) {
            return
        }
        if (inventory.isFull()) {
            inventoryFull()
            return
        }
        val removed = inventory.addToLimit("${potion}_3", amount.coerceAtMost(stored))
        set("habitat_store_$potion", stored - removed)
    }

    private fun Player.store(potion: String, amount: Int) {
        val stored = get("habitat_store_$potion", 0)
        if (stored == MAXIMUM) {
            message("You cannot store any more of those potions in here.") // TODO proper message
            return
        }
        val added = inventory.removeToLimit("${potion}_3", amount.coerceAtMost(MAXIMUM - stored))
        if (added > 0) {
            set("habitat_store_$potion", stored + added)
        }
    }

    private companion object {
        private const val MAXIMUM = 30
    }
}

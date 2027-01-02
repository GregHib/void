package content.skill.constitution.drink

import content.entity.player.bank.BankDeposit
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * Herblore Habitat potions all last five minutes. The mining and woodcutting potions open a
 * banking window rather than sending every resource to the bank, though the roll is repeated on
 * each resource gathered, so in practice the window is usually refreshed before it closes.
 */
private const val INTERVAL = 25
private const val DURATION = 500 / INTERVAL
private const val BANK_DURATION = 75 / INTERVAL
private const val BANK_PERCENT = 11

const val JUJU_HERB_ONE_IN = 3
const val JUJU_SHARK_PERCENT = 30

private val EFFECTS = listOf(
    "juju_mining",
    "juju_woodcutting",
    "juju_farming",
    "juju_fishing",
    "scentless",
    "saradomins_blessing",
    "guthixs_gift",
    "zamoraks_favour",
)

private val WINDOWS = listOf("juju_mining_bank", "juju_woodcutting_bank")

fun Player.startJuju(effect: String) {
    set(effect, DURATION)
    timers.restart(effect)
}

fun Player.jujuActive(effect: String): Boolean = timers.contains(effect)

/**
 * Rolls for the banking window on every resource gathered, then banks [amount] of [item] while
 * that window is open. The resource passes through the inventory so it is deposited with the
 * same checks as a bank booth. Returns false when it could not be banked, closing the window so
 * the caller keeps its normal inventory handling rather than destroying the resource.
 */
fun Player.jujuBank(effect: String, item: String, amount: Int): Boolean {
    if (jujuActive(effect) && random.nextInt(100) < BANK_PERCENT) {
        set("${effect}_bank", BANK_DURATION)
        timers.restart("${effect}_bank")
    }
    if (!jujuActive("${effect}_bank")) {
        return false
    }
    val carried = inventory.count(item)
    if (!inventory.add(item, amount)) {
        return false
    }
    BankDeposit.deposit(this, inventory, Item(item, amount), amount, check = false)
    val remaining = inventory.count(item) - carried
    if (remaining > 0) {
        inventory.remove(item, remaining)
        timers.stop("${effect}_bank")
        return false
    }
    gfx("${effect}_bank")
    return true
}

class Juju : Script {

    init {
        playerSpawn {
            for (timer in EFFECTS) {
                if (get(timer, 0) > 0) {
                    timers.restart(timer)
                }
            }
        }

        playerDeath {
            for (timer in EFFECTS + WINDOWS) {
                clear(timer)
            }
        }

        for (timer in EFFECTS + WINDOWS) {
            timerStart(timer) { INTERVAL }
            timerTick(timer) {
                val remaining = dec(timer)
                // https://runescape.wiki/w/Scentless_potion?oldid=3861365
                if (remaining == 2 && timer in EFFECTS) {
                    message("<orange>Your ${potionName(timer)} is about to wear off.")
                }
                if (remaining <= 0) Timer.CANCEL else Timer.CONTINUE
            }
            timerStop(timer) { logout ->
                if (!logout) {
                    // Cleared beforehand on death
                    if (contains(timer) && timer in EFFECTS) {
                        message("<orange>Your ${potionName(timer)} wears off.")
                    }
                    clear(timer)
                }
            }
        }

        // https://runescape.wiki/w/Juju_cooking_potion?oldid=3609890
        consumable("juju_cooking_potion*") {
            message("You can't bring yourself to drink the vile liquid. It's more of a marinade.")
            false
        }

        consumable("juju_hunter_potion*") {
            message("You decide that only plants are likely to enjoy the taste of this potion.")
            false
        }
    }

    private fun potionName(effect: String): String {
        val potion = ItemDefinitions.getOrNull("${effect}_potion_1") ?: ItemDefinitions.get("${effect}_1")
        val name = potion.name.substringBefore(" (")
        return if (name.endsWith("potion")) name.lowercase() else name
    }
}

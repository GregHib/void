package content.minigame.bounty_hunter

import content.area.wilderness.inFullPvp
import content.area.wilderness.wildernessLevel
import content.entity.combat.killer
import content.entity.player.bank.isNote
import content.entity.player.kept.ItemsKeptOnDeath
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.chat.Colours
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochSeconds
import java.util.concurrent.TimeUnit

const val MAX_EARNING_POTENTIAL = 100

var Player.earningPotential: Int
    get() = get("earning_potential", 0)
    set(value) = set("earning_potential", value.coerceIn(0, MAX_EARNING_POTENTIAL))

/**
 * Whether a player stands to lose enough on death to earn from kills, or be worth killing
 */
fun Player.risksEnough(): Boolean = risk() >= 1.0

/**
 * How many times over a player would lose the wealth needed on death
 */
fun Player.risk(): Double {
    var required = if (World.members) 75_000L else 25_000L
    if (bountyWorld && Settings["world.bounty.keepItem", false]) {
        required += 1000
    }
    return riskedWealth() / required.toDouble()
}

/**
 * Value of everything that would be lost on death
 */
fun Player.riskedWealth(): Long {
    val items = ItemsKeptOnDeath.getAllOrdered(this)
    return value(items) - value(ItemsKeptOnDeath.kept(this, items))
}

/**
 * Noted items don't count
 */
private fun value(items: List<Item>) = items.filter { !it.isNote }.sumOf { it.def.cost.toLong() * it.amount }

/**
 * Builds up while risking items in danger, slower and only up to a point outside of hot zones such as the Wilderness,
 * and is spent on better drops
 * https://runescape.wiki/w/Earning_potential?oldid=3492732
 */
class EarningPotential : Script {

    init {
        playerSpawn {
            if (playerKillingWorld) {
                updateText()
            }
        }

        variableSet("earning_potential") { _, _, _ ->
            if (playerKillingWorld) {
                updateText()
            }
        }

        timerTick("bounty_minute") {
            // Next to nobody can attack in the parts of the Wilderness without a level
            val attackable = pvpWorld || wildernessLevel > 0
            val limit = if (inHotZone) MAX_EARNING_POTENTIAL else 40
            if (attackable && earningPotential < limit && risksEnough() && inc("earning_potential_minutes") >= 30) {
                clear("earning_potential_minutes")
                earningPotential = (earningPotential + if (inHotZone) 25 else 10).coerceAtMost(limit)
            }
            Timer.CONTINUE
        }

        // Makes up for losing a lot, by how much and how often isn't known
        playerDeath {
            val killer = killer
            if (!playerKillingWorld || killer !is Player || !(inFullPvp || finishingFight(killer)) || !risksEnough() || hasClock("earning_potential_compensated", epochSeconds())) {
                return@playerDeath
            }
            start("earning_potential_compensated", TimeUnit.MINUTES.toSeconds(30).toInt(), epochSeconds())
            earningPotential += 25
        }

        // Escaping a fight by teleporting costs a fifth, once it's certain to succeed
        teleportTakeOff("*") { item ->
            if (playerKillingWorld && inDanger && attackedByPlayer && item != "ring_of_life") {
                set("bounty_escaping", true)
            } else {
                clear("bounty_escaping")
            }
            true
        }

        teleportLand("*") {
            if (contains("bounty_escaping")) {
                clear("bounty_escaping")
                earningPotential -= earningPotential / 5
            }
        }
    }

    private fun Player.updateText() {
        // Colours seen in footage: 95+ green, 64 yellow, 23-25 orange, 15 and below red
        val colour = when {
            earningPotential >= 75 -> "green"
            earningPotential >= 50 -> "yellow"
            earningPotential >= 20 -> "red_orange"
            else -> "red"
        }
        set("earning_potential_text", Colours.replaceCustomTags("EP: <$colour>$earningPotential%"))
    }
}

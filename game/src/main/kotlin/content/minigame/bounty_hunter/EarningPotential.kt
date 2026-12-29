package content.minigame.bounty_hunter

import content.area.wilderness.inWilderness
import content.entity.combat.attacker
import content.entity.combat.underAttack
import content.entity.player.kept.ItemsKeptOnDeath
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer

const val MAX_EARNING_POTENTIAL = 100

var Player.earningPotential: Int
    get() = get("earning_potential", 0)
    set(value) = set("earning_potential", value.coerceIn(0, MAX_EARNING_POTENTIAL))

/**
 * Whether a player stands to lose enough on death to earn from kills, or be worth killing
 */
fun Player.risksEnough(): Boolean {
    var required = if (World.members) 75_000L else 25_000L
    if (Settings["world.bounty.keepItem", false]) {
        required += 1000
    }
    val items = ItemsKeptOnDeath.getAllOrdered(this)
    val carried = items.sumOf { it.def.cost.toLong() * it.amount }
    val kept = ItemsKeptOnDeath.kept(this, items).sumOf { it.def.cost.toLong() * it.amount }
    return carried - kept >= required
}

/**
 * Builds up while risking items in the Wilderness, all of which is a hot zone, and is spent on better drops
 * https://runescape.wiki/w/Earning_potential?oldid=3492732
 */
class EarningPotential : Script {

    init {
        playerSpawn {
            if (bountyWorld) {
                updateText()
            }
        }

        variableSet("earning_potential") { _, _, _ ->
            if (bountyWorld) {
                updateText()
            }
        }

        timerTick("bounty_minute") {
            if (earningPotential < MAX_EARNING_POTENTIAL && risksEnough() && inc("earning_potential_minutes") >= 30) {
                clear("earning_potential_minutes")
                earningPotential += 25
            }
            Timer.CONTINUE
        }

        // Escaping a fight by teleporting costs a fifth, once it's certain to succeed
        teleportTakeOff("*") { item ->
            if (bountyWorld && inWilderness && underAttack && attacker is Player && item != "ring_of_life") {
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
        set("earning_potential_text", "EP: $earningPotential%")
    }
}

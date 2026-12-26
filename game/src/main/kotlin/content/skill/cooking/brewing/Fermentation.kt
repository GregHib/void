package content.skill.cooking.brewing

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.engine.timer.epochMinutes
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.type.random
import java.util.concurrent.TimeUnit

/**
 * A brew has a chance to ferment every 12 hours, including while logged out, and needs to do so twice.
 * https://runescape.wiki/w/Brewing?oldid=3843317
 */
class Fermentation : Script {

    private val vats = listOf("brewing_vat_1", "brewing_vat_2")

    init {
        playerSpawn {
            for (vat in vats) {
                sendVariable(vat)
                sendVariable(vat.replace("vat", "barrel"))
            }
            if (vats.any { fermenting(it) }) {
                timers.start("brewing", true)
            }
        }

        timerStart("brewing") { restart ->
            if (restart) 0 else TimeUnit.MINUTES.toTicks(1)
        }

        // Death stops every timer
        timerStop("brewing") {
            if (dead && vats.any { fermenting(it) }) {
                timers.start("brewing")
            }
        }

        timerTick("brewing") {
            for (vat in vats) {
                catchUp(vat)
            }
            if (vats.any { fermenting(it) }) TimeUnit.MINUTES.toTicks(1) else Timer.CANCEL
        }
    }

    private fun Player.fermenting(vat: String) = get(vat, "empty").contains("_brewing_")

    private fun Player.catchUp(vat: String) {
        val now = epochMinutes()
        while (fermenting(vat)) {
            val turn = get("${vat}_turn", now)
            if (turn > now) {
                return
            }
            set("${vat}_turn", turn + Settings["cooking.brewing.mins", 720].coerceAtLeast(1))
            ferment(vat)
        }
    }

    private fun Player.ferment(vat: String) {
        val contents = get(vat, "empty")
        val brew = contents.substringBefore("_brewing_")
        // "less than 1/100" brews finish in one turn, the exact rate is a guess
        val skip = random.nextInt(200) == 0
        if (!skip && random.nextInt(5) != 0) {
            return
        }
        if (!skip && contents.endsWith("_1")) {
            set(vat, "${brew}_brewing_2")
            return
        }
        // The 2011 wiki disagrees with itself on the odds, these are from https://oldschool.runescape.wiki/w/Brewing#Brewing_outcomes
        val mature = if (get("${vat}_stuff", false)) 82 else 6
        val roll = random.nextInt(128)
        set(
            vat,
            when {
                roll < 16 -> if (brew == "cider") "bad_cider" else "bad_ale"
                roll < 16 + mature -> "${brew}_mature"
                else -> "${brew}_normal"
            },
        )
    }
}

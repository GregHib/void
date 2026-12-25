package content.minigame.blast_furnace

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.timer.Timer

class TemperatureGauge : Script {

    init {
        objectOperate("Read", "blast_furnace_gauge") {
            open("blast_furnace_gauge")
        }

        interfaceOpened("blast_furnace_gauge") {
            read(this)
            softTimers.start("blast_furnace_gauge")
        }

        interfaceClosed("blast_furnace_gauge") {
            softTimers.stop("blast_furnace_gauge")
            clear("blast_furnace_gauge_broken_part")
            clear("blast_furnace_gauge_low_fuel")
        }

        timerStart("blast_furnace_gauge") { 1 }

        timerTick("blast_furnace_gauge") {
            read(this)
            Timer.CONTINUE
        }
    }

    private fun read(player: Player) {
        val foreman = BlastFurnace.foreman() ?: return
        player.interfaces.sendAnimation("blast_furnace_gauge", "needle", FIRST_NEEDLE_ANIMATION + BlastFurnace.temperature(foreman))
        flag(player, "broken_part", BlastFurnace.broken())
        flag(player, "low_fuel", BlastFurnace.coke(foreman) <= BlastFurnace.MAX_COKE / 3)
        BlastFurnace.helped(player)
    }

    /**
     * Warning signs slide out from behind the gauge and back in again
     */
    private fun flag(player: Player, flag: String, out: Boolean) {
        if (player["blast_furnace_gauge_$flag", false] == out) {
            return
        }
        player["blast_furnace_gauge_$flag"] = out
        player.interfaces.sendAnimation("blast_furnace_gauge", flag, "blast_furnace_${flag}_${if (out) "out" else "in"}")
    }

    companion object {
        /**
         * One animation for each position of the needle, 2452 to 2552
         */
        private const val FIRST_NEEDLE_ANIMATION = 2452
    }
}

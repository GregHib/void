package content.minigame.gnomeball

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.timer.Timer
import world.gregs.voidps.type.random

/**
 * The cheerleaders by the pitch never stop their routine
 */
class GnomeballCheerleaders : Script {

    init {
        npcSpawn("cheerleader") {
            softTimers.start("gnome_cheerleading")
        }

        npcTimerStart("gnome_cheerleading") {
            2
        }

        npcTimerTick("gnome_cheerleading") {
            anim("gnome_cheer_${random.nextInt(1, 9)}")
            Timer.CONTINUE
        }
    }
}

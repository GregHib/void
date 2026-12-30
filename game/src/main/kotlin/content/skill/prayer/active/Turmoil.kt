package content.skill.prayer.active

import content.entity.combat.inCombat
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.timer.Timer

class Turmoil : Script {

    init {
        variableSet("turmoil_target") { _, _, target ->
            if (target != null) {
                softTimers.startIfAbsent("turmoil_boost")
            }
        }

        timerStart("turmoil_boost") { 1 }

        // Turning Turmoil off and on mid-fight keeps the boost: https://runescape.wiki/w/Turmoil?oldid=4117114
        timerTick("turmoil_boost") { if (inCombat) Timer.CONTINUE else Timer.CANCEL }

        timerStop("turmoil_boost") {
            clear("turmoil_target")
            clear("turmoil_attack_bonus")
            clear("turmoil_strength_bonus")
            clear("turmoil_defence_bonus")
        }
    }
}

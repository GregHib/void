package content.minigame.herblore_habitat

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.timer.Timer

/**
 * Heals 10 more life points every second for 10 seconds, eating another only starts it again
 * https://runescape.wiki/w/Juju_gumbo?oldid=3919568
 */
class JujuFood : Script {

    init {
        consumed("baron_shark,juju_gumbo") { _, _ ->
            set("juju_healing", 10)
            timers.restart("juju_healing")
        }

        timerStart("juju_healing") { 2 }

        timerTick("juju_healing") {
            levels.restore(Skill.Constitution, 10)
            val remaining = dec("juju_healing")
            when {
                remaining <= 0 -> Timer.CANCEL
                remaining % 3 == 0 -> 1 // A second is 1.67 ticks
                else -> 2
            }
        }

        playerDeath {
            timers.stop("juju_healing")
        }
    }
}

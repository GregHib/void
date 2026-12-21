package content.entity.effect

import content.skill.prayer.praying
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.Player

val Character.frozen: Boolean get() = hasClock("frozen")

val Character.frozenImmune: Boolean get() = !frozen && hasClock("freeze_immunity")

fun Character.freeze(target: Character, ticks: Int, force: Boolean = false): Boolean {
    if (target.frozen) {
        (this as? Player)?.message("Your target is already held by a magical force.")
        return false
    } else if (target.frozenImmune) {
        (this as? Player)?.message("The target is currently immune to that spell.")
        return false
    }
    (target as? Player)?.message("You have been frozen!")
    target.freeze(ticks, force)
    return true
}

/**
 * Counted on clocks as an npc has one timer, which poison or anything else starting would take
 */
fun Character.freeze(ticks: Int, force: Boolean = false) {
    val protect = praying("protect_from_magic") || praying("deflect_magic")
    // A tick longer as the target has already had its move on the tick it's frozen
    val duration = (if (force || !protect) ticks else ticks / 2) + 1
    start("frozen", duration)
    start("movement_delay", duration)
    freezeImmune(duration + 5)
}

fun Character.freezeImmune(ticks: Int) {
    start("freeze_immunity", ticks)
}

class Freeze : Script {

    init {
        playerDeath { thaw(this) }
        npcDeath { thaw(this) }
    }

    private fun thaw(character: Character) {
        if (character.frozen) {
            character.stop("movement_delay")
        }
        character.stop("frozen")
        character.stop("freeze_immunity")
    }
}

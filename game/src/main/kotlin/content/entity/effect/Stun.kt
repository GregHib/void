package content.entity.effect

import content.entity.combat.hit.directHit
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.sound

val Character.stunned: Boolean get() = hasClock("stunned")

val Character.stunImmune: Boolean get() = this is NPC && def["immune_stun", false]

/**
 * @param delay whether hits and other queued actions also wait until the stun ends
 */
fun Character.stun(target: Character, ticks: Int, hit: Int = -1, delay: Boolean = true, message: Boolean = true, gfx: String = "stun_long"): Boolean {
    if (target.stunned) {
        (this as? Player)?.message("This target is already stunned.") // TODO
        return false
    } else if (target.stunImmune) {
        (this as? Player)?.message("The target is immune to being stunned.") // TODO
        return false
    }
    if (hit != -1) {
        target.directHit(hit)
    }
    target.gfx(gfx)
    target.sound("stunned")
    if (message) {
        target.message("You've been stunned!")
    }
    if (delay) {
        target.delay = ticks
    }
    target.start("stunned", ticks)
    // Don't cut a longer freeze short
    if (!target.hasClock("movement_delay") || target.remaining("movement_delay") in 0 until ticks) {
        target.start("movement_delay", ticks)
    }
    return true
}

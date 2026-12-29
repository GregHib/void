package content.skill.magic.book.modern

import content.skill.magic.spell.spell
import content.skill.prayer.protectMagic
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.timer.Timer
import kotlin.math.ceil
import kotlin.math.sign

val Character.teleBlocked: Boolean get() = teleBlockCounter > 0

val Character.teleBlockImmune: Boolean get() = teleBlockCounter < 0

var Character.teleBlockCounter: Int
    get() = if (this is Player) get("teleport_block", 0) else this["teleport_block", 0]
    set(value) = if (this is Player) {
        set("teleport_block", value)
    } else {
        this["teleport_block"] = value
    }

fun Player.teleBlock(target: Character, ticks: Int) {
    if (target.teleBlocked) {
        message("This player is already effected by this spell.", ChatType.Filter)
        return
    }
    if (target.teleBlockImmune) {
        return
    }
    // Counts down once every time the timer ticks
    target.teleBlockCounter = ceil(ticks / INTERVAL.toDouble()).toInt()
    target.softTimers.start("teleport_block")
}

private const val INTERVAL = 50

fun Character.teleBlockImmunity(minutes: Int) {
    softTimers.start("teleport_block")
}

fun Character.unblockTeleport() {
    softTimers.stop("teleport_block")
}

class TeleportBlock : Script {

    init {
        combatPrepare("magic") { target ->
            if (spell == "teleport_block" && target is NPC) {
                message("You can't use that against an NPC.")
                false
            } else {
                true
            }
        }

        playerSpawn {
            if (teleBlocked) {
                // Accounts saved while the counter was still in ticks would be blocked for hours
                teleBlockCounter = teleBlockCounter.coerceAtMost(MAX_COUNT)
                softTimers.restart("teleport_block")
            }
        }

        timerStart("teleport_block", ::block)
        timerTick("teleport_block", ::tick)

        timerStop("teleport_block") { logout ->
            // Timers are stopped as if logging out on death too
            if (!logout || dead) {
                clear("teleport_block")
            }
        }
    }

    fun block(player: Player, restart: Boolean): Int {
        if (player.teleBlockImmune) {
            return Timer.CANCEL
        }
        if (!restart) {
            if (player.protectMagic()) {
                player.teleBlockCounter = (player.teleBlockCounter / 2).coerceAtLeast(1)
            }
            player.message("You have been teleblocked.")
        }
        return INTERVAL
    }

    fun tick(player: Player): Int {
        val blocked = player.teleBlocked
        player.teleBlockCounter -= player.teleBlockCounter.sign
        when (player.teleBlockCounter) {
            0 -> {
                if (blocked) {
                    player.message("Your teleblock has worn off.")
                } else {
                    player.message("Your teleblock resistance has worn off.")
                }
                return Timer.CANCEL
            }
            -1 -> player.message("Your teleblock resistance is about to wear off.")
            1 -> player.message("Your teleblock is about to wear off.")
        }
        return Timer.CONTINUE
    }

    private companion object {
        // Tele Block lasts at most five minutes, counted down every 50 ticks
        private const val MAX_COUNT = 10
    }
}

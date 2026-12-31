package content.social.report

import content.social.friend.findOnline
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.intArg
import world.gregs.voidps.engine.client.command.modCommand
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.AuditLog
import java.util.concurrent.TimeUnit

// Max value rather than -1 as small numbers are loaded back from saves as ints
const val PERMANENT = Int.MAX_VALUE

/**
 * Current time as an epoch second; punishments don't need sub-second precision
 */
fun epochSeconds(): Int = (System.currentTimeMillis() / 1000).toInt()

val Player.isMuted: Boolean
    get() = this["muted_until", 0] > epochSeconds()

fun Player.mute(hours: Int = 48, rule: Rule? = null) {
    this["muted_until"] = epochSeconds() + TimeUnit.HOURS.toSeconds(hours.toLong()).toInt()
    addBlackMark(rule)
    message("You have been temporarily muted due to breaking a rule.")
}

fun Player.permMute() {
    this["muted_until"] = PERMANENT
    message("You have been permanently muted due to breaking a rule.")
}

fun Player.unmute() {
    clear("muted_until")
}

/**
 * Informs a muted player why their chat attempt was blocked
 */
fun Player.sendMuteMessage() {
    val until = this["muted_until", 0]
    if (until == PERMANENT) {
        message("You are permanently muted because of breaking a rule.")
    } else {
        val day = TimeUnit.DAYS.toSeconds(1)
        val days = (until - epochSeconds() + day - 1) / day
        message("You are temporarily muted because of breaking a rule. This mute will remain for a further $days ${"day".plural(days)}. To prevent further mutes please read the rules.")
    }
}

class Mute(val accounts: AccountDefinitions, val punishments: Punishments) : Script {

    init {
        modCommand("mute", stringArg("player-name", autofill = accounts.displayNames.keys), intArg("hours", optional = true), intArg("rule-id", desc = "id of the rule broken", optional = true), desc = "Temporarily mute a player so they can't chat") { args ->
            val hours = args.getOrNull(1)?.toIntOrNull() ?: 48
            val rule = args.getOrNull(2)?.let { Rule.byId(it.toIntOrNull() ?: -1) ?: return@modCommand message("Invalid rule id '$it'.") }
            val target = findOnline(args[0]) ?: args[0]
            punishments.punish(this, args[0], Punishment.Mute, hours, rule) ?: return@modCommand
            message("${args[0]} has been muted for $hours hours.")
            AuditLog.event(this, "muted", target, hours)
        }

        modCommand("perm_mute", stringArg("player-name", autofill = accounts.displayNames.keys), intArg("rule-id", desc = "id of the rule broken", optional = true), desc = "Permanently mute a player so they can't chat") { args ->
            val rule = args.getOrNull(1)?.let { Rule.byId(it.toIntOrNull() ?: -1) ?: return@modCommand message("Invalid rule id '$it'.") }
            val target = findOnline(args[0]) ?: args[0]
            val marks = punishments.punish(this, args[0], Punishment.PermMute, rule = rule) ?: return@modCommand
            if (marks < BLACK_MARK_LIMIT) {
                message("${args[0]} has $marks black marks; $BLACK_MARK_LIMIT are required for a permanent mute.")
                return@modCommand
            }
            message("${args[0]} has been permanently muted.")
            AuditLog.event(this, "perm_muted", target)
        }

        modCommand("unmute", stringArg("player-name", autofill = accounts.displayNames.keys), desc = "Remove a player's mute") { args ->
            val target = findOnline(args[0]) ?: args[0]
            punishments.punish(this, args[0], Punishment.Unmute) ?: return@modCommand
            message("${args[0]} has been unmuted.")
            AuditLog.event(this, "unmuted", target)
        }
    }
}

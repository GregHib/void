package content.social.report

import content.social.friend.findOnline
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.intArg
import world.gregs.voidps.engine.client.command.modCommand
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.event.AuditLog
import java.util.concurrent.TimeUnit

val Player.isBanned: Boolean
    get() = this["banned_until", 0] > epochSeconds()

fun Player.ban(hours: Int = 48, rule: Rule? = null) {
    this["banned_until"] = epochSeconds() + TimeUnit.HOURS.toSeconds(hours.toLong()).toInt()
    addBlackMark(rule)
}

fun Player.permBan() {
    this["banned_until"] = PERMANENT
}

fun Player.unban() {
    clear("banned_until")
}

class Ban(val accounts: AccountDefinitions, val punishments: Punishments) : Script {

    init {
        modCommand("ban", stringArg("player-name", autofill = accounts.displayNames.keys), intArg("hours", optional = true), desc = "Temporarily ban a player from logging in") { args ->
            val hours = args.getOrNull(1)?.toIntOrNull() ?: 48
            val target = findOnline(args[0]) ?: args[0]
            if (punishments.punish(args[0], Punishment.Ban, hours) == null) {
                message("Unable to find player '${args[0]}'.")
                return@modCommand
            }
            AuditLog.event(this, "banned", target, hours)
            message("${args[0]} has been banned for $hours hours.")
        }

        modCommand("perm_ban", stringArg("player-name", autofill = accounts.displayNames.keys), desc = "Permanently ban a player from logging in") { args ->
            val target = findOnline(args[0]) ?: args[0]
            val marks = punishments.punish(args[0], Punishment.PermBan)
            if (marks == null) {
                message("Unable to find player '${args[0]}'.")
                return@modCommand
            }
            if (marks < BLACK_MARK_LIMIT) {
                message("${args[0]} has $marks black marks; $BLACK_MARK_LIMIT are required for a permanent ban.")
                return@modCommand
            }
            AuditLog.event(this, "perm_banned", target)
            message("${args[0]} has been permanently banned.")
        }

        modCommand("unban", stringArg("player-name", autofill = accounts.displayNames.keys), desc = "Remove a player's ban") { args ->
            if (punishments.punish(args[0], Punishment.Unban) == null) {
                message("Unable to find player '${args[0]}'.")
                return@modCommand
            }
            AuditLog.event(this, "unbanned", args[0])
            message("${args[0]} has been unbanned.")
        }
    }
}

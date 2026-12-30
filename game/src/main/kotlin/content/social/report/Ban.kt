package content.social.report

import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.command.intArg
import world.gregs.voidps.engine.client.command.modCommand
import world.gregs.voidps.engine.client.command.stringArg
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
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

class Ban(val accounts: AccountDefinitions, val manager: AccountManager, val storage: AccountStorage) : Script {

    init {
        modCommand("ban", stringArg("player-name", autofill = accounts.displayNames.keys), intArg("hours", optional = true), desc = "Temporarily ban a player from logging in") { args ->
            val hours = args.getOrNull(1)?.toIntOrNull() ?: 48
            val until = epochSeconds() + TimeUnit.HOURS.toSeconds(hours.toLong()).toInt()
            val target = Players.find(args[0])
            if (target != null) {
                target.ban(hours)
                AuditLog.event(this, "banned", target, hours)
                manager.logout(target, false)
            } else if (!banOffline(args[0], until)) {
                message("Unable to find player '${args[0]}'.")
                return@modCommand
            } else {
                AuditLog.event(this, "banned", args[0], hours)
            }
            message("${args[0]} has been banned for $hours hours.")
        }

        modCommand("perm_ban", stringArg("player-name", autofill = accounts.displayNames.keys), desc = "Permanently ban a player from logging in") { args ->
            val target = Players.find(args[0])
            if (target != null) {
                if (target.blackMarks < BLACK_MARK_LIMIT) {
                    message("${args[0]} has ${target.blackMarks} black marks; $BLACK_MARK_LIMIT are required for a permanent ban.")
                    return@modCommand
                }
                target.permBan()
                AuditLog.event(this, "perm_banned", target)
                manager.logout(target, false)
            } else {
                var marks = 0
                val found = editOffline(args[0]) { variables ->
                    marks = blackMarks(variables).size
                    if (marks >= BLACK_MARK_LIMIT) {
                        variables["banned_until"] = PERMANENT
                    }
                }
                if (!found) {
                    message("Unable to find player '${args[0]}'.")
                    return@modCommand
                }
                if (marks < BLACK_MARK_LIMIT) {
                    message("${args[0]} has $marks black marks; $BLACK_MARK_LIMIT are required for a permanent ban.")
                    return@modCommand
                }
                AuditLog.event(this, "perm_banned", args[0])
            }
            message("${args[0]} has been permanently banned.")
        }

        modCommand("unban", stringArg("player-name", autofill = accounts.displayNames.keys), desc = "Remove a player's ban") { args ->
            val target = Players.find(args[0])
            if (target != null) {
                target.unban()
            } else if (!editOffline(args[0]) { it.remove("banned_until") }) {
                message("Unable to find player '${args[0]}'.")
                return@modCommand
            }
            AuditLog.event(this, "unbanned", args[0])
            message("${args[0]} has been unbanned.")
        }
    }

    /**
     * The account name behind an offline player's display name, with underscores standing in for
     * spaces, falling back to treating the input as an account name.
     */
    private fun offlineAccount(displayName: String): String = accounts.get(displayName.replace('_', ' '))?.accountName ?: displayName

    /**
     * Bans an offline player's saved account and adds a black mark
     */
    private suspend fun banOffline(displayName: String, until: Int): Boolean = editOffline(displayName) { variables ->
        variables["banned_until"] = until
        variables["black_marks"] = blackMarks(variables) + blackMark()
    }

    private fun blackMarks(variables: Map<String, Any>) = activeBlackMarks((variables["black_marks"] as? List<*>)?.filterIsInstance<String>() ?: emptyList())

    /**
     * Changes the variables saved for a player who isn't on this world, logging them out if they're on another
     */
    private suspend fun editOffline(displayName: String, change: (MutableMap<String, Any>) -> Unit): Boolean = storage.edit(offlineAccount(displayName), online = {}) { save ->
        val variables = save.variables.toMutableMap()
        change(variables)
        save.copy(variables = variables)
    }
}

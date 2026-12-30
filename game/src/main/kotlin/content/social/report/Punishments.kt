package content.social.report

import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import java.util.concurrent.TimeUnit

enum class Punishment(val variable: String) {
    Ban("banned_until"),
    PermBan("banned_until"),
    Unban("banned_until"),
    Mute("muted_until"),
    PermMute("muted_until"),
    Unmute("muted_until"),
}

/**
 * Bans and mutes accounts whether their player is in the world, the lobby or offline
 */
class Punishments(
    private val storage: AccountStorage,
    private val accounts: AccountDefinitions,
    private val manager: AccountManager,
    private val saveQueue: SaveQueue,
) {

    /**
     * Permanent punishments are only given to accounts with at least [BLACK_MARK_LIMIT] active black marks
     * @param hours length of a temporary punishment
     * @param rule broken, recorded with the black mark of a temporary punishment
     * @return the number of active black marks the account already had, or null if there's no account called [displayName]
     */
    suspend fun punish(displayName: String, type: Punishment, hours: Int = 48, rule: Rule? = null): Int? {
        val name = account(displayName) ?: return null
        val player = Players.findByAccount(name)
        if (player != null) {
            val marks = punish(player, type, hours, rule)
            if (!player["logged_out", false]) {
                // Logging out saves them as well, others would only have it until the server stops unexpectedly
                saveQueue.save(player)
            }
            return marks
        }
        var marks = 0
        val found = storage.edit(name, online = { marks = punish(it, type, hours, rule) }) { save ->
            val variables = save.variables.toMutableMap()
            marks = punish(variables, type, hours, rule)
            save.copy(variables = variables)
        }
        return if (found) marks else null
    }

    private fun account(displayName: String): String? {
        val name = displayName.replace('_', ' ')
        return (Players.find(name)?.accountName ?: accounts.get(name)?.accountName ?: accounts.getByAccount(displayName)?.accountName)
    }

    private suspend fun punish(player: Player, type: Punishment, hours: Int, rule: Rule?): Int {
        val marks = player.blackMarks
        when (type) {
            Punishment.Ban -> player.ban(hours, rule)
            Punishment.PermBan -> if (marks >= BLACK_MARK_LIMIT) player.permBan()
            Punishment.Unban -> player.unban()
            Punishment.Mute -> player.mute(hours, rule)
            Punishment.PermMute -> if (marks >= BLACK_MARK_LIMIT) player.permMute()
            Punishment.Unmute -> player.unmute()
        }
        if (player.isBanned) {
            manager.logout(player, safely = false)
        }
        return marks
    }

    private fun punish(variables: MutableMap<String, Any>, type: Punishment, hours: Int, rule: Rule?): Int {
        val marks = activeBlackMarks((variables["black_marks"] as? List<*>)?.filterIsInstance<String>() ?: emptyList())
        when (type) {
            Punishment.Ban, Punishment.Mute -> {
                variables[type.variable] = epochSeconds() + TimeUnit.HOURS.toSeconds(hours.toLong()).toInt()
                variables["black_marks"] = marks + blackMark(rule)
            }
            Punishment.PermBan, Punishment.PermMute -> if (marks.size >= BLACK_MARK_LIMIT) variables[type.variable] = PERMANENT
            Punishment.Unban, Punishment.Unmute -> variables.remove(type.variable)
        }
        return marks.size
    }
}

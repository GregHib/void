package content.social.report

import com.github.michaelbull.logging.InlineLogger
import content.social.friend.findOnline
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import world.gregs.voidps.engine.Contexts
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.message
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Lobby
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
 * Bans and mutes accounts whether their player is in the world, the lobby, on another world or offline
 */
class Punishments(
    private val storage: AccountStorage,
    private val accounts: AccountDefinitions,
    private val manager: AccountManager,
    private val worlds: Worlds,
    private val saveQueue: SaveQueue,
) {
    private val logger = InlineLogger()
    private val replies = mutableMapOf<Int, CompletableDeferred<Int>>()
    private var requests = 0

    init {
        worlds.receive("punish") { (world, id, account, type, hours, rule) ->
            Script.launch {
                val here = Players.findByAccount(account) != null || Lobby.findByAccount(account) != null
                val marks = if (here) apply(account, Punishment.valueOf(type), hours.toInt(), rule.toIntOrNull()?.let(Rule::byId)) else null
                worlds.send("punished", id, (marks ?: NOT_HERE).toString(), world = world.toInt())
            }
        }

        worlds.receive("punished") { (id, marks) ->
            replies[id.toInt()]?.complete(marks.toInt())
        }
    }

    /**
     * Permanent punishments are only given to accounts with at least [BLACK_MARK_LIMIT] active black marks
     * @param hours length of a temporary punishment
     * @param rule broken, recorded with the black mark of a temporary punishment
     * @return the number of active black marks the account already had, or null after telling the [moderator] why it failed
     */
    suspend fun punish(moderator: Player, displayName: String, type: Punishment, hours: Int = 48, rule: Rule? = null): Int? {
        val name = account(displayName)
        if (name == null) {
            moderator.message("Unable to find player '$displayName'.")
            return null
        }
        try {
            return ask(name, type, hours, rule) ?: apply(name, type, hours, rule)
        } catch (e: TimeoutCancellationException) {
            // It could still be given, and giving it here as well would add a second black mark
            logger.warn { "World of $name didn't answer." }
            moderator.message("The world '$displayName' is on didn't answer. Check if it worked before trying again.")
            return null
        } catch (e: IllegalStateException) {
            logger.warn(e) { "Unable to punish $name." }
            moderator.message("Unable to reach the world '$displayName' is on. Please try again in a minute.")
            return null
        }
    }

    /**
     * Asks the world the player is on to punish them, so they aren't logged out to be muted
     * @return null if they aren't on another world
     */
    private suspend fun ask(account: String, type: Punishment, hours: Int, rule: Rule?): Int? {
        val world = worlds.world(account)
        if (world == null || world == Settings.world || worlds.list().none { it.id == world && it.online }) {
            return null
        }
        val id = ++requests
        val reply = CompletableDeferred<Int>()
        replies[id] = reply
        worlds.send("punish", Settings.world.toString(), id.toString(), account, type.name, hours.toString(), rule?.id?.toString() ?: "", world = world)
        try {
            val marks = withTimeout(REPLY_MS) { reply.await() }
            return withContext(Contexts.Game) { marks.takeIf { it != NOT_HERE } }
        } finally {
            withContext(Contexts.Game) { replies.remove(id) }
        }
    }

    private suspend fun apply(name: String, type: Punishment, hours: Int, rule: Rule?): Int? {
        val player = Players.findByAccount(name)
        if (player != null && !player["logout_saved", false]) {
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
        return findOnline(name)?.accountName ?: accounts.get(name)?.accountName ?: accounts.getByAccount(displayName)?.accountName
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

    private operator fun <T> List<T>.component6(): T = this[5]

    private companion object {
        private const val NOT_HERE = -1
        private const val REPLY_MS = 10_000L
    }
}

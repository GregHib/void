package content.social.report

import com.github.michaelbull.logging.InlineLogger
import content.social.chat.ChatHistory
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
import world.gregs.voidps.engine.data.Offence
import world.gregs.voidps.engine.data.Reports
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import java.util.concurrent.TimeUnit

enum class Punishment(val variable: String, val offence: String) {
    Ban("banned_until", Offence.BAN),
    PermBan("banned_until", Offence.BAN),
    Unban("banned_until", Offence.BAN),
    Mute("muted_until", Offence.MUTE),
    PermMute("muted_until", Offence.MUTE),
    Unmute("muted_until", Offence.MUTE),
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
    private val reports: Reports,
) {
    private val logger = InlineLogger()
    private val replies = mutableMapOf<Int, CompletableDeferred<Int>>()
    private var requests = 0

    init {
        worlds.receive("punish") { (world, id, account, type, hours, rule, moderator) ->
            Script.launch {
                val here = Players.findByAccount(account) != null || Lobby.findByAccount(account) != null
                val marks = if (here) apply(moderator ?: "", account, Punishment.valueOf(type), hours.toInt(), rule.toIntOrNull()?.let(Rule::byId)) else null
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
     * @param rule broken, recorded with the offence, and the black mark of a temporary punishment
     * @return the number of active black marks the account already had, or null after telling the [moderator] why it failed
     */
    suspend fun punish(moderator: Player, displayName: String, type: Punishment, hours: Int = 48, rule: Rule? = null): Int? {
        val name = account(displayName)
        if (name == null) {
            moderator.message("Unable to find player '$displayName'.")
            return null
        }
        try {
            return ask(moderator.accountName, name, type, hours, rule) ?: apply(moderator.accountName, name, type, hours, rule)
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
    private suspend fun ask(moderator: String, account: String, type: Punishment, hours: Int, rule: Rule?): Int? {
        val world = worlds.world(account)
        if (world == null || world == Settings.world || worlds.list().none { it.id == world }) {
            return null
        }
        val id = ++requests
        val reply = CompletableDeferred<Int>()
        replies[id] = reply
        worlds.send("punish", Settings.world.toString(), id.toString(), account, type.name, hours.toString(), rule?.id?.toString() ?: "", moderator, world = world)
        try {
            val marks = withTimeout(REPLY_MS) { reply.await() }
            return withContext(Contexts.Game) { marks.takeIf { it != NOT_HERE } }
        } finally {
            withContext(Contexts.Game) { replies.remove(id) }
        }
    }

    private suspend fun apply(moderator: String, name: String, type: Punishment, hours: Int, rule: Rule?): Int? {
        val evidence = ChatHistory.recent(name)
        val player = Players.findByAccount(name)
        if (player != null && !player["logout_saved", false]) {
            val marks = punish(player, type, hours, rule)
            if (!player["logged_out", false]) {
                // Logging out saves them as well, others would only have it until the server stops unexpectedly
                saveQueue.save(player)
            }
            record(moderator, name, type, rule, marks, player[type.variable, 0], player["black_marks", emptyList()], evidence)
            return marks
        }
        var marks = 0
        var until = 0
        var blackMarks = emptyList<String>()
        val online: suspend (Player) -> Unit = {
            marks = punish(it, type, hours, rule)
            until = it[type.variable, 0]
            blackMarks = it["black_marks", emptyList()]
        }
        val found = storage.edit(name, online) { save ->
            val variables = save.variables.toMutableMap()
            marks = punish(variables, type, hours, rule)
            until = variables[type.variable] as? Int ?: 0
            blackMarks = blackMarks(variables)
            save.copy(variables = variables)
        }
        if (!found) {
            return null
        }
        record(moderator, name, type, rule, marks, until, blackMarks, evidence)
        return marks
    }

    /**
     * Keeps the offence, or that earlier punishments were ended, for the player to see and appeal on the website
     * @param marks active black marks the account had before
     */
    private fun record(moderator: String, name: String, type: Punishment, rule: Rule?, marks: Int, until: Int, blackMarks: List<String>, evidence: List<String>) {
        val permanent = type == Punishment.PermBan || type == Punishment.PermMute
        when (type) {
            Punishment.Unban, Punishment.Unmute -> reports.end(name, type.offence, epochSeconds())
            else -> if (!permanent || marks >= BLACK_MARK_LIMIT) {
                reports.queue(
                    Offence(
                        account = name,
                        moderator = moderator,
                        type = type.offence,
                        rule = rule?.id ?: -1,
                        ruleName = rule?.title ?: "Moderator discretion",
                        issued = epochSeconds(),
                        expires = until,
                        blackMark = if (permanent) null else blackMarks.lastOrNull(),
                        evidence = evidence,
                    ),
                )
            }
        }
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
        val marks = activeBlackMarks(blackMarks(variables))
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

    private fun blackMarks(variables: Map<String, Any>) = (variables["black_marks"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()

    private operator fun <T> List<T>.component6(): T = this[5]

    // Missing from a world still on the version before offences were kept
    private operator fun <T> List<T>.component7(): T? = getOrNull(6)

    private companion object {
        private const val NOT_HERE = -1
        private const val REPLY_MS = 10_000L
    }
}

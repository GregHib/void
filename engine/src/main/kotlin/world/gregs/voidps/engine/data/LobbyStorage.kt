package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Saves the few things which can be changed from the lobby as soon as they change, leaving the rest of the
 * account alone so changes made elsewhere in the meantime (password resets, bans) aren't undone.
 */
class LobbyStorage(
    private val accounts: AccountStorage,
    io: CoroutineDispatcher = Dispatchers.IO,
    private val retryMillis: Long = TimeUnit.MINUTES.toMillis(Settings["storage.save.retryMinutes", 5].toLong()),
) {
    private data class Changes(val friends: Map<String, ClanRank>, val ignores: List<String>, val variables: Map<String, Any?>)

    private val logger = InlineLogger()
    private val scope = CoroutineScope(SupervisorJob() + io)

    /** Latest changes of each account, replaced if there are more before they've been written */
    private val pending = ConcurrentHashMap<String, Changes>()
    private val saves = ConcurrentHashMap<String, Job>()

    @Volatile
    private var stopping = false

    /**
     * Does nothing if [player] hasn't changed since they were last saved
     */
    fun save(player: Player) {
        val changes = Changes(player.friends.toMap(), player.ignores.toList(), variables.associateWith { player.variables.get<Any>(it) })
        if (player.get<Changes>("lobby_changes") == changes) {
            return
        }
        player["lobby_changes"] = changes
        val name = player.accountName
        pending[name] = changes
        saves.compute(name) { _, job -> job ?: scope.launch(start = CoroutineStart.LAZY) { write(name) } }!!.start()
    }

    private suspend fun write(name: String) {
        var failedAt: Long? = null
        while (true) {
            val changes = pending.getValue(name)
            try {
                val saved = accounts.editLobby(name) { save ->
                    val variables = save.variables.toMutableMap()
                    for ((key, value) in changes.variables) {
                        if (value == null) variables.remove(key) else variables[key] = value
                    }
                    save.copy(friends = changes.friends, ignores = changes.ignores, variables = variables)
                }
                if (!saved) {
                    logger.warn { "Not saving lobby changes for $name as their account isn't used by this world any more." }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val now = System.currentTimeMillis()
                if (failedAt == null) {
                    failedAt = now
                    logger.error(e) { "Error saving lobby changes for $name, retrying." }
                }
                if (!stopping && now - failedAt < retryMillis) {
                    delay(RETRY_DELAY_MS)
                    continue
                }
                logger.error(e) { "Giving up on saving lobby changes for $name." }
            }
            failedAt = null
            pending.remove(name, changes)
            // Checked together with [save] starting another, so changes made just now are never left behind
            if (saves.compute(name) { _, job -> if (pending.containsKey(name)) job else null } == null) {
                return
            }
        }
    }

    fun saving(accountName: String) = saves.containsKey(accountName)

    /**
     * Waits for changes to [accountName] to be written, so it can be loaded again
     */
    suspend fun await(accountName: String) {
        saves[accountName]?.join()
    }

    /**
     * Waits for everything to be written, without retrying for long as the server is stopping
     */
    suspend fun stop() {
        stopping = true
        saves.values.toList().joinAll()
    }

    private companion object {
        private const val RETRY_DELAY_MS = 1000L
        private val variables = listOf("public_status", "private_status", "trade_status", "clan_chat", "clan_name", "loot_share", "last_login_day", "last_login_address")
    }
}

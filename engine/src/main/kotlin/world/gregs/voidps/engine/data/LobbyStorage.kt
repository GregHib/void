package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import world.gregs.voidps.engine.entity.character.player.Player
import java.util.concurrent.ConcurrentHashMap

/**
 * Saves the few things which can be changed from the lobby as soon as they change, leaving the rest of the
 * account alone so changes made elsewhere in the meantime (password resets, bans) aren't undone.
 */
class LobbyStorage(
    private val accounts: AccountStorage,
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val logger = InlineLogger()
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val saves = ConcurrentHashMap<String, Job>()

    fun save(player: Player) {
        val name = player.accountName
        val friends = player.friends.toMap()
        val ignores = player.ignores.toList()
        val changes: Map<String, Any?> = variables.associateWith { player.variables.get<Any>(it) }
        val previous = saves[name]
        val job = scope.launch {
            previous?.join()
            try {
                accounts.edit(name, online = {}) { save ->
                    val variables = save.variables.toMutableMap()
                    for ((key, value) in changes) {
                        if (value == null) variables.remove(key) else variables[key] = value
                    }
                    save.copy(friends = friends, ignores = ignores, variables = variables)
                }
            } catch (e: Exception) {
                logger.error(e) { "Error saving lobby changes for $name." }
            }
        }
        saves[name] = job
        job.invokeOnCompletion { saves.remove(name, job) }
    }

    /**
     * Waits for changes to [accountName] to be written, so it can be loaded again
     */
    suspend fun await(accountName: String) {
        saves[accountName]?.join()
    }

    private companion object {
        private val variables = listOf("public_status", "private_status", "trade_status", "clan_chat", "clan_name", "last_login_day", "last_login_address")
    }
}

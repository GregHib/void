package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import world.gregs.voidps.engine.Contexts
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.RemotePlayers
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reloads offline account definitions from [storage] so external changes
 * (website password resets, imported accounts) apply without a server restart.
 */
class AccountDefinitionsReloader(
    private val storage: Storage,
    private val definitions: AccountDefinitions,
    private val saveQueue: SaveQueue,
    io: CoroutineDispatcher = Dispatchers.IO,
    private val game: CoroutineDispatcher = Contexts.Game,
) {
    private val logger = InlineLogger()
    private val reloading = Mutex()
    private val waiting = AtomicBoolean(false)

    // SupervisorJob so a failed reload doesn't cancel the scope and kill future reloads
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val handler = CoroutineExceptionHandler { _, exception ->
        logger.error(exception) { "Error reloading account definitions!" }
    }

    /**
     * Loads account data on the io dispatcher and merges it on the game thread.
     * Players online or in the lobby and accounts with pending saves or changed in the meantime are skipped as their
     * in-memory state may be newer than storage, as are the friends chats of players on other worlds.
     * @return false if a reload is already in progress
     */
    fun reload(onComplete: (Int) -> Unit = {}): Boolean {
        if (!reloading.tryLock()) {
            return false
        }
        scope.launch(handler) {
            try {
                load(onComplete)
            } finally {
                reloading.unlock()
            }
        }
        return true
    }

    /**
     * Reloads everything as it is now or later, waiting for a reload in progress and trying again until it succeeds
     */
    fun catchUp() {
        if (!waiting.compareAndSet(false, true)) {
            return
        }
        scope.launch(handler) {
            while (true) {
                try {
                    reloading.withLock {
                        waiting.set(false)
                        load()
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(e) { "Error reloading account definitions, trying again." }
                }
                if (!waiting.compareAndSet(false, true)) {
                    return@launch
                }
                delay(RETRY_MS)
            }
        }
    }

    private suspend fun load(onComplete: (Int) -> Unit = {}) {
        val (online, changed) = withContext(game) { online() to definitions.track() }
        try {
            val names = storage.names()
            val clans = storage.clans()
            withContext(game) {
                definitions.untrack()
                val skipped = online + online() + changed
                val count = definitions.merge(names, clans.filterValues { RemotePlayers.findByAccount(it.owner) == null }) { account ->
                    account.lowercase() in skipped || saveQueue.saving(account)
                }
                logger.info { "Reloaded $count account definitions." }
                onComplete(count)
            }
        } finally {
            definitions.untrack()
        }
    }

    private fun online(): Set<String> = (Players + Lobby).mapTo(HashSet()) { it.accountName.lowercase() }

    private companion object {
        private const val RETRY_MS = 5_000L
    }
}

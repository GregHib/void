package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.*
import world.gregs.voidps.engine.client.ui.chat.plural
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import java.lang.Runnable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class SaveQueue(
    private val storage: Storage,
    private val fallback: Storage = storage,
    private val botStorage: Storage = storage,
    // SupervisorJob so a failed save doesn't cancel the scope and kill future saves
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val worlds: Worlds = Worlds.Single,
    private val retryMillis: Long = TimeUnit.MINUTES.toMillis(Settings["storage.save.retryMinutes", 5].toLong()),
) : Runnable {
    private val pending = ConcurrentHashMap<String, PlayerSave>()
    private val failing = ConcurrentHashMap<String, Long>()
    private val bots = ConcurrentHashMap.newKeySet<String>()
    private val leaving = ConcurrentHashMap.newKeySet<String>()
    private val changed = ConcurrentHashMap.newKeySet<String>()
    private val logger = InlineLogger()
    private var job: Job? = null

    private val handler = CoroutineExceptionHandler { _, exception ->
        logger.error(exception) { "Unexpected error in the save queue!" }
    }

    override fun run() {
        if (pending.isEmpty()) {
            return
        }
        val job = job
        if (job != null && job.isActive) {
            return
        }
        this.job = scope.save(pending.values.toList())
    }

    fun direct(): Job {
        val online = Players.filter { (!it.contains("bot") || saveBots) && !it["logout_saved", false] }.map { player ->
            player.copy().also { if (player.contains("bot")) bots.add(it.name) }
        }
        val names = online.mapTo(HashSet()) { it.name }
        val queued = pending.values.filter { it.name !in names }
        return scope.save(online + queued, retry = false)
    }

    suspend fun awaitInFlight() {
        job?.join()
    }

    private fun CoroutineScope.save(accounts: List<PlayerSave>, retry: Boolean = true) = launch(handler) {
        withContext(NonCancellable) {
            val start = System.currentTimeMillis()
            val failures = mutableListOf<PlayerSave>()
            var error: Exception? = null
            val (botAccounts, playerAccounts) = accounts.partition { it.name in bots }
            if (playerAccounts.isNotEmpty() || botAccounts.isEmpty()) {
                error = write(storage, playerAccounts, failures)
            }
            if (botAccounts.isNotEmpty()) {
                error = write(botStorage, botAccounts, failures) ?: error
            }
            val saved = accounts.filter { account -> failures.none { it === account } }
            clearPending(saved)
            clearFailing(saved)
            if (saved.isNotEmpty()) {
                logger.info { "Saved ${saved.size} ${"account".plural(saved.size)} in ${System.currentTimeMillis() - start}ms" }
            }
            if (error != null && failures.isNotEmpty()) {
                failed(failures, error, retry)
            }
        }
    }

    /**
     * Write [accounts] to [storage] together, and if that fails, one at a time: one account the storage can't take
     * (a variable of a type it can't store) mustn't hold back every other account saved with it.
     * Failures in a row mean the storage itself is failing (e.g. the database is down), not one account: after
     * [MAX_FAILURES_IN_A_ROW] the rest count as failed without being tried, so an outage costs a couple of extra
     * attempts, not one per account, and the fallback isn't held up (a shutdown save most of all).
     * @return the error, with the accounts that still failed added to [failures]; null if all were written
     */
    private fun write(storage: Storage, accounts: List<PlayerSave>, failures: MutableList<PlayerSave>): Exception? {
        try {
            storage.save(accounts)
            return null
        } catch (e: Exception) {
            if (accounts.size <= 1) {
                failures.addAll(accounts)
                return e
            }
            var error: Exception? = null
            var inARow = 0
            for ((index, account) in accounts.withIndex()) {
                if (inARow >= MAX_FAILURES_IN_A_ROW) {
                    failures.addAll(accounts.subList(index, accounts.size))
                    break
                }
                try {
                    storage.save(listOf(account))
                    inARow = 0
                } catch (single: Exception) {
                    failures.add(account)
                    error = error ?: single
                    inARow++
                }
            }
            return error
        }
    }

    private fun failed(accounts: List<PlayerSave>, exception: Exception, retry: Boolean) {
        val exhausted = if (retry) exhausted(accounts) else accounts
        if (exhausted.isEmpty()) {
            logger.error(exception) { "Error saving ${accounts.size} ${"account".plural(accounts.size)}, retrying next tick." }
            return
        }
        logger.error(exception) { "Giving up on ${exhausted.size} ${"account".plural(exhausted.size)}, writing to fallback storage: ${exhausted.joinToString { it.name }}" }
        try {
            fallback.save(exhausted)
        } catch (e: Exception) {
            logger.error(e) { "Fallback save failed!" }
        }
        clearPending(exhausted)
        clearFailing(exhausted)
    }

    private fun exhausted(accounts: List<PlayerSave>): List<PlayerSave> {
        val now = System.currentTimeMillis()
        return accounts.filter { now - (failing.putIfAbsent(it.name, now) ?: now) >= retryMillis }
    }

    private fun clearFailing(accounts: List<PlayerSave>) {
        for ((name) in accounts) {
            failing.remove(name)
        }
    }

    private fun clearPending(accounts: List<PlayerSave>) {
        for (account in accounts) {
            bots.remove(account.name)
            pending.computeIfPresent(account.name) { name, current ->
                if (current !== account) {
                    return@computeIfPresent current
                }
                if (changed.remove(name)) {
                    worlds.send("account", name)
                }
                // Before it stops counting as saving, as then it can be claimed again
                if (leaving.remove(name)) {
                    worlds.release(name)
                }
                null
            }
        }
    }

    /**
     * Does nothing once they've been saved for the last time, as the account could have been changed since
     */
    fun save(player: Player) {
        if (player["logout_saved", false]) {
            return
        }
        val bot = player.contains("bot")
        if (bot && !saveBots) {
            return
        }
        if (Settings["storage.disabled", false]) {
            worlds.release(player.accountName)
            return
        }
        val save = player.copy()
        if (bot) {
            bots.add(save.name)
        }
        pending[player.accountName] = save
        if (!bot && player["logged_out", false]) {
            // After it's pending so an earlier save finishing now can't release it before this one is written
            leaving.add(player.accountName)
        }
    }

    /**
     * Loads a previously saved bot account, if bots are being saved and one exists with this [name].
     */
    fun loadBot(name: String): PlayerSave? {
        if (!saveBots || saving(name)) {
            return null
        }
        return botStorage.load(name)
    }

    /**
     * Account names saved in the bot storage, empty if bots aren't being saved.
     */
    fun savedBotNames(): List<String> {
        if (!saveBots) {
            return emptyList()
        }
        return botStorage.names().values.map { it.accountName }
    }

    fun saving(name: String) = pending.containsKey(name)

    /**
     * Tells other worlds that account [name] has changed, once it has been written as they read it from storage
     */
    fun announce(name: String) {
        changed.add(name)
        if (!saving(name) && changed.remove(name)) {
            worlds.send("account", name)
        }
    }

    /**
     * Applies [change] to a save waiting to be written so it isn't lost when that save reaches storage
     * @return the changed save, or null if no save is pending for [name]
     */
    fun edit(name: String, change: (PlayerSave) -> PlayerSave): PlayerSave? = pending.computeIfPresent(name) { _, save -> change(save) }

    fun empty(): Boolean = pending.isEmpty()

    companion object {
        private const val MAX_FAILURES_IN_A_ROW = 2
        private val saveBots: Boolean by Settings.bool("storage.bots.save", false)
    }
}

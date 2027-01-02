package world.gregs.voidps.engine.data

import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * Stops accounts being loaded and edited at the same time, as both claim and give up the same session (see [Worlds])
 */
class AccountLocks {
    private val locked = ConcurrentHashMap.newKeySet<String>()

    fun tryLock(accountName: String) = locked.add(accountName.lowercase())

    suspend fun lock(accountName: String) {
        while (!tryLock(accountName)) {
            delay(WAIT_MS)
        }
    }

    fun locked(accountName: String) = accountName.lowercase() in locked

    fun unlock(accountName: String) {
        locked.remove(accountName.lowercase())
    }

    private companion object {
        private const val WAIT_MS = 20L
    }
}

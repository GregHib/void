package world.gregs.voidps.engine.data

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves abuse reports and offences off the game thread, falling back to [fallback] storage on failure
 */
class Reports(
    private val storage: Storage,
    private val fallback: Storage = storage,
    // SupervisorJob so a failed save doesn't cancel the scope and kill future saves
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val retryMillis: Long = 10_000L,
) {
    private val logger = InlineLogger()

    private val fallbackHandler = CoroutineExceptionHandler { _, exception ->
        logger.error(exception) { "Fallback report save failed!" }
    }

    fun queue(report: AbuseReport) = save { it.saveReport(report) }

    fun queue(offence: Offence) = save { it.saveOffence(offence) }

    /**
     * Ends the punishments of a [type] which [account] still has
     */
    fun end(account: String, type: String, time: Int) = save { it.endOffences(account, type, time) }

    private fun save(write: (Storage) -> Unit) {
        if (Settings["storage.disabled", false]) {
            return
        }
        val handler = CoroutineExceptionHandler { _, exception ->
            logger.error(exception) { "Error saving report, trying once more." }
            scope.launch(fallbackHandler) {
                // Accounts made by logging in can't have offences until they've been saved for the first time
                delay(retryMillis)
                withContext(NonCancellable) {
                    write(fallback)
                }
            }
        }
        scope.launch(handler) {
            withContext(NonCancellable) {
                write(storage)
            }
        }
    }
}

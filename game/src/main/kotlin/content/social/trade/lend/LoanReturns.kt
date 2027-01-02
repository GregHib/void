package content.social.trade.lend

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.delay
import world.gregs.voidps.engine.Script
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.timer.epochSeconds

/**
 * Gives lenders their item back once the borrower returned it, whether they're in the world, on another one or offline
 */
class LoanReturns(
    private val storage: AccountStorage,
    private val worlds: Worlds,
    private val saveQueue: SaveQueue,
) {
    private val logger = InlineLogger()

    init {
        worlds.receive("loan_returned") { (lender, borrower) ->
            Script.launch { release(lender, borrower) }
        }
    }

    /**
     * Ends the loan of [borrower], who no longer has the item
     */
    fun returned(borrower: Player) {
        val name: String? = borrower["borrowed_from"]
        val early = borrower.remaining("borrow_timeout", epochSeconds()) > 0
        Loan.reset(borrower)
        if (name == null) {
            logger.error { "Unable to find borrowed item partner for $borrower" }
            return
        }
        // Changes made after saving for logout would be lost
        val lender = Players.findByAccount(name)?.takeUnless { it["logout_saved", false] }
        if (lender != null) {
            release(lender, borrower.accountName)
            return
        }
        if (!early) {
            // The lender's time is up as well
            return
        }
        Script.launch {
            // Otherwise both could have the item if this world stopped unexpectedly
            saveQueue.save(borrower)
            while (saveQueue.saving(borrower.accountName)) {
                delay(SAVING_MS)
            }
            val world = worlds.world(name)
            if (world != null && world != Settings.world && worlds.list().any { it.id == world && it.online }) {
                worlds.send("loan_returned", name, borrower.accountName, world = world)
            } else {
                release(name, borrower.accountName)
            }
        }
    }

    private suspend fun release(lender: String, borrower: String) {
        try {
            storage.edit(lender, online = { release(it, borrower) }) { save ->
                if (save.variables["lent_to"] == borrower) save.copy(variables = save.variables - "lend_timeout") else save
            }
        } catch (e: IllegalStateException) {
            // They'll get it once the time is up
            logger.warn(e) { "Unable to return the item $borrower borrowed from $lender." }
        }
    }

    /**
     * Could have lent something to someone else by the time they're told
     */
    private fun release(lender: Player, borrower: String) {
        if (lender["lent_to", ""] == borrower) {
            lender.stop("lend_timeout")
            lender.softTimers.stop("loan_message")
        }
    }

    private companion object {
        private const val SAVING_MS = 100L
    }
}

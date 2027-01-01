package content.social.trade.lend

import WorldTest
import content.social.trade.loanReturnedItems
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.epochSeconds
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import world.gregs.voidps.network.login.registration.RegistrationResponse
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class LoanReturnsTest : WorldTest() {

    private lateinit var received: (List<String>) -> Unit

    @Test
    fun `Offline lender gets an item returned early at their next login`() = runBlocking {
        offline("lender", borrower = "borrower")
        val borrower = borrower()

        Loan.returnLoan(borrower)

        assertFalse(borrower.inventory.contains("abyssal_whip_lent"))
        assertNull(borrower.get<String>("borrowed_from"))
        eventually { lender()["lend_timeout"] == null }
    }

    @Test
    fun `Offline lender who lent to someone else since keeps waiting`() = runBlocking {
        offline("lender", borrower = "someone")

        LoanReturns(get(), Worlds.Single, get()).returned(borrower())
        tick(2)
        delay(300)

        assertNotNull(lender()["lend_timeout"])
    }

    @Test
    fun `Lender on another world is told once the borrower is saved`() = runBlocking {
        offline("lender", borrower = "borrower")
        val worlds = worlds(online = true)
        val saveQueue: SaveQueue = mockk(relaxed = true)
        every { saveQueue.saving("borrower") } returnsMany listOf(true, true, false)

        LoanReturns(get(), worlds, saveQueue).returned(borrower())

        verify(timeout = 5_000) {
            saveQueue.save(match { !it.contains("borrowed_item") })
            worlds.send("loan_returned", "lender", "borrower", world = 2)
        }
        assertNotNull(lender()["lend_timeout"])
    }

    @Test
    fun `Lender whose world stopped is treated as offline`() = runBlocking {
        offline("lender", borrower = "borrower")
        val worlds = worlds(online = false)

        LoanReturns(get(), worlds, get()).returned(borrower())

        eventually { lender()["lend_timeout"] == null }
        verify(exactly = 0) { worlds.send("loan_returned", *anyVararg(), world = any()) }
    }

    @Test
    fun `Lender is given their item when told by another world`() = runBlocking {
        LoanReturns(get(), worlds(online = true), get())
        val lender = createPlayer(name = "told") // Not the lender who tests before this could still be freeing
        get<AccountDefinitions>().add(lender)
        lender.loanReturnedItems.add("abyssal_whip")
        lender["lent_to"] = "borrower"
        lender.start("lend_timeout", 3600, epochSeconds())
        lender.softTimers.start("loan_message")
        assertTrue(lender.softTimers.contains("loan_message"))

        received.invoke(listOf("told", "someone"))
        delay(300)
        assertTrue(lender.softTimers.contains("loan_message"))

        received.invoke(listOf("told", "borrower"))
        eventually { !lender.contains("lent_to") && !lender.contains("lend_timeout") }
        assertFalse(lender.softTimers.contains("loan_message"))
    }

    private fun worlds(online: Boolean): Worlds {
        val worlds: Worlds = mockk(relaxed = true)
        every { worlds.receive("loan_returned", any()) } answers { received = secondArg() }
        every { worlds.world("lender") } returns 2
        every { worlds.list() } returns listOf(WorldListing(2, 0, players = if (online) 1 else WorldListing.OFFLINE))
        return worlds
    }

    private fun borrower(): Player {
        val borrower = createPlayer(name = "borrower")
        borrower.inventory.add("abyssal_whip_lent")
        borrower["borrowed_item"] = "abyssal_whip_lent"
        borrower["borrowed_from"] = "lender"
        borrower.start("borrow_timeout", 3600, epochSeconds())
        return borrower
    }

    private suspend fun offline(name: String, borrower: String) {
        get<AccountDefinitions>().remove(name)
        File(settings["storage.players.path"] as String, "$name.toml").delete()
        assertEquals(RegistrationResponse.SUCCESS, get<PlayerAccountLoader>().create(name, "hash", displayName = null, "localhost"))
        get<AccountStorage>().edit(name, online = {}) { it.copy(variables = it.variables + mapOf("lent_to" to borrower, "lend_timeout" to epochSeconds() + 3600)) }
    }

    private fun lender() = get<Storage>().load("lender")!!.variables

    private suspend fun eventually(condition: () -> Boolean) = withTimeout(5_000) {
        while (!condition()) {
            tick()
            delay(20)
        }
    }
}

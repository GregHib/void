package world.gregs.voidps.engine.data

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class ReportsTest {

    @Test
    fun `Offence of an account which isn't saved yet is tried again later`() {
        Settings.load(mapOf("storage.disabled" to "false"))
        val scheduler = TestCoroutineScheduler()
        val scope = CoroutineScope(StandardTestDispatcher(scheduler) + SupervisorJob())
        val offence: Offence = mockk()
        val storage: Storage = mockk()
        every { storage.saveOffence(offence) } throws IllegalStateException("Unable to find account") andThen Unit

        Reports(storage, scope = scope).queue(offence)
        scheduler.runCurrent()
        verify(exactly = 1) { storage.saveOffence(offence) }

        scheduler.advanceUntilIdle()
        verify(exactly = 2) { storage.saveOffence(offence) }
    }
}

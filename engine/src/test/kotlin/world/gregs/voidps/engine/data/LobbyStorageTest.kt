package world.gregs.voidps.engine.data

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.script.KoinMock
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
internal class LobbyStorageTest : KoinMock() {

    private val saved = mutableListOf<PlayerSave>()
    private var fail = false
    private var gate: CompletableDeferred<Unit>? = null
    private val accounts: AccountStorage = mockk {
        coEvery { edit("bob", any(), any()) } coAnswers {
            gate?.await()
            check(!fail) { "Storage is down" }
            saved.add(thirdArg<(PlayerSave) -> PlayerSave>().invoke(PlayerSave("bob", "hash", Tile.EMPTY, IntArray(0), emptyList(), IntArray(0), true, IntArray(0), IntArray(0), emptyMap(), emptyMap(), emptyMap(), emptyList(), emptyArray(), emptyList(), emptyMap(), emptyMap(), emptyList())))
            true
        }
    }
    private val player = Player(accountName = "bob")

    private fun TestScope.storage() = LobbyStorage(accounts, StandardTestDispatcher(testScheduler), retryMillis = 60_000)

    @Test
    fun `Only saves when something changed`() = runTest {
        val storage = storage()
        storage.save(player)
        storage.await("bob")
        storage.save(player)
        storage.await("bob")
        assertEquals(1, saved.size)

        player.friends["jim"] = ClanRank.Friend
        storage.save(player)
        storage.await("bob")
        assertEquals(setOf("jim"), saved.last().friends.keys)
    }

    @Test
    fun `Changes made while saving are saved together afterwards`() = runTest {
        val storage = storage()
        gate = CompletableDeferred()
        storage.save(player)
        runCurrent()
        repeat(100) {
            player.friends["friend$it"] = ClanRank.Friend
            storage.save(player)
        }
        gate!!.complete(Unit)
        storage.await("bob")

        assertEquals(2, saved.size)
        assertEquals(100, saved.last().friends.size)
        assertFalse(storage.saving("bob"))
    }

    @Test
    fun `Failed saves are retried`() = runTest {
        val storage = storage()
        fail = true
        storage.save(player)
        testScheduler.advanceTimeBy(5_000)
        assertTrue(storage.saving("bob"))
        assertTrue(saved.isEmpty())

        player.ignores.add("jim")
        storage.save(player)
        fail = false
        storage.await("bob")

        assertEquals(listOf("jim"), saved.single().ignores)
    }

    @Test
    fun `Stopping waits for saves without retrying forever`() = runTest {
        val storage = storage()
        storage.save(player)
        storage.stop()
        assertEquals(1, saved.size)

        fail = true
        player.ignores.add("jim")
        storage.save(player)
        storage.stop()
        assertFalse(storage.saving("bob"))
    }
}

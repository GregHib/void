import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.koin.test.get
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.entity.character.player.Players

class WorldTestIsolationTest : WorldTest() {

    @Test
    fun `Logout left unfinished by a test doesn't remove the next test's player`() {
        val previous = createPlayer(name = "previous")
        runTest { get<AccountManager>().logout(previous, false) }
        afterEach()

        beforeEach()
        val next = createPlayer(name = "next")
        tick(5)

        assertTrue(Players.any { it === next })
    }
}

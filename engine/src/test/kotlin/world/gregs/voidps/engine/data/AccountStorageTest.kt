package world.gregs.voidps.engine.data

import io.mockk.coEvery
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.koin.dsl.module
import world.gregs.voidps.engine.client.variable.StringValues
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.data.config.VariableDefinition
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.data.exchange.Claim
import world.gregs.voidps.engine.data.exchange.OpenOffers
import world.gregs.voidps.engine.data.exchange.PriceHistory
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.script.KoinMock
import world.gregs.voidps.type.Tile
import kotlin.concurrent.thread
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountStorageTest : KoinMock() {

    private val definitions = AccountDefinitions()

    override val modules = listOf(
        module {
            single { definitions }
        },
    )

    private lateinit var storage: AccountStorage
    private lateinit var files: Storage
    private lateinit var saveQueue: SaveQueue
    private val saved = mutableMapOf<String, PlayerSave>()
    private var writes = 0
    private var onSave: (() -> Unit)? = null
    private var online: Player? = null

    private val password: (PlayerSave) -> PlayerSave = { it.copy(password = "new") }
    private val none: suspend (Player) -> Unit = { fail("Player ${it.accountName} shouldn't be online") }

    @BeforeEach
    fun setup() {
        saved.clear()
        writes = 0
        onSave = null
        Settings.load(mapOf("storage.disabled" to "false"))
        VariableDefinitions.set(mapOf("display_name" to VariableDefinition.CustomVariableDefinition(StringValues, null, persistent = true)))
        val dispatcher = UnconfinedTestDispatcher()
        files = object : Storage {
            override fun names(): Map<String, AccountDefinition> = emptyMap()

            override fun clans(): Map<String, Clan> = emptyMap()

            override fun save(accounts: List<PlayerSave>) {
                writes++
                for (account in accounts) {
                    saved[account.name] = account
                }
                onSave?.invoke()
                onSave = null
            }

            override fun offers(days: Int): OpenOffers = OpenOffers()

            override fun saveOffers(offers: OpenOffers) {
            }

            override fun claims(): Map<Int, Claim> = emptyMap()

            override fun saveClaims(claims: Map<Int, Claim>) {
            }

            override fun priceHistory(): Map<String, PriceHistory> = emptyMap()

            override fun savePriceHistory(history: Map<String, PriceHistory>) {
            }

            override fun saveReport(report: AbuseReport) {
            }

            override fun create(account: PlayerSave): Boolean = false

            override fun exists(accountName: String): Boolean = saved.containsKey(accountName)

            override fun load(accountName: String): PlayerSave? = saved[accountName]

            override fun accounts(): List<PlayerSave> = saved.values.toList()
        }
        saveQueue = SaveQueue(files, scope = CoroutineScope(dispatcher))
        definitions.merge(mapOf("bob" to AccountDefinition("bob", "Bob", "", "old")), emptyMap()) { false }
        saved["bob"] = save("bob", mapOf("display_name" to "Bob"))
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, dispatcher, dispatcher)
    }

    @AfterEach
    fun teardown() {
        Players.clear()
        Lobby.clear()
        online = null
    }

    @Test
    fun `Account is logged out of another world before it's edited`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        coEvery { worlds.claim("bob", edit = true) } returnsMany listOf(Worlds.Claim.Online, Worlds.Claim.Online, Worlds.Claim.Leaving, Worlds.Claim.Granted)
        saveQueue = SaveQueue(files, worlds = worlds)
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(), UnconfinedTestDispatcher(), worlds)

        assertTrue(storage.edit("bob", none, password))

        assertEquals("new", saved["bob"]?.password)
        coVerifyOrder {
            worlds.send("kick", "bob")
            worlds.claim("bob", edit = true)
            worlds.release("bob")
            worlds.send("account", "bob")
        }
        verify(exactly = 1) { worlds.send("kick", "bob") }
    }

    @Test
    fun `Player who enters another world while the account is claimed is logged out`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        coEvery { worlds.claim("bob", edit = true) } returnsMany listOf(Worlds.Claim.Leaving) + List(12) { Worlds.Claim.Online } + Worlds.Claim.Granted
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(), UnconfinedTestDispatcher(), worlds)

        assertTrue(storage.edit("bob", none, password))

        // Again after a second as the first could have been lost
        verify(exactly = 2) { worlds.send("kick", "bob") }
    }

    @Test
    fun `Changes from the lobby aren't saved once another world has the account`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        coEvery { worlds.claim("bob", edit = true) } returnsMany listOf(Worlds.Claim.Online, Worlds.Claim.Granted, Worlds.Claim.Held)
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(), UnconfinedTestDispatcher(), worlds)

        assertFalse(storage.editLobby("bob", password))
        // They've been on another world and left again
        assertFalse(storage.editLobby("bob", password))
        assertEquals(0, writes)
        verify(exactly = 1) { worlds.release("bob") }
        verify(exactly = 0) { worlds.send("kick", any()) }

        assertTrue(storage.editLobby("bob", password))
        assertEquals("new", saved["bob"]?.password)
    }

    @Test
    fun `Player who was saved for the last time is edited in storage`() = runTest {
        val player = login()
        player["logged_out"] = true
        assertTrue(storage.edit("bob", { it.passwordHash = "first" }) { fail("Not saved yet") })

        saveQueue.save(player)
        player["logout_saved"] = true
        assertTrue(storage.edit("bob", none) { it.copy(password = it.password + "_second") })
        saveQueue.run()
        assertEquals("first_second", saved["bob"]?.password)

        assertTrue(storage.edit("bob", none, password))
        saveQueue.save(player)
        saveQueue.run()
        runBlocking { saveQueue.direct().join() }

        assertEquals("new", saved["bob"]?.password)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
    }

    @Test
    fun `Account in the lobby stays claimed after it's edited`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        coEvery { worlds.claim("bob", edit = true) } returns Worlds.Claim.Held
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(), UnconfinedTestDispatcher(), worlds)

        assertTrue(storage.edit("bob", none, password))

        verify(exactly = 0) { worlds.release(any()) }
    }

    @Test
    fun `Account isn't edited while it's being logged in`() = runTest {
        val locks = AccountLocks()
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler), locks = locks)
        locks.lock("Bob")
        val edit = async { storage.edit("bob", { it.passwordHash = "new" }, password) }
        delay(500)
        assertEquals(0, writes)

        val player = login()
        locks.unlock("bob")

        assertTrue(edit.await())
        assertEquals("new", player.passwordHash)
        assertEquals(0, writes)
        assertTrue(locks.tryLock("bob"))
    }

    @Test
    fun `Offline account is edited in storage`() = runTest {
        assertTrue(storage.edit("bob", none, password))

        assertEquals("new", saved["bob"]?.password)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
        assertEquals(1, writes)
        assertFalse(saveQueue.saving("bob"))
    }

    @Test
    fun `Online player is edited in memory and queued for saving`() = runTest {
        val player = login()

        assertTrue(storage.edit("bob", { it.passwordHash = "new" }) { fail("Player is online") })

        assertEquals("new", player.passwordHash)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
        assertTrue(saveQueue.saving("bob"))
        assertEquals(0, writes)
    }

    @Test
    fun `Player in the lobby is edited in memory and storage`() = runTest {
        val player = Player(accountName = "bob", passwordHash = "old")
        Lobby.add(player)
        var edits = 0

        assertTrue(storage.edit("bob", { edits++ }, password))

        assertEquals(1, edits)
        assertEquals("new", saved["bob"]?.password)
        assertFalse(saveQueue.saving("bob"))
    }

    @Test
    fun `Other worlds are told once a waiting save is written`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        saveQueue = SaveQueue(files, scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)), worlds = worlds)
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler), worlds)
        saveQueue.save(Player(accountName = "bob", passwordHash = "old"))

        assertTrue(storage.edit("bob", none, password))
        verify(exactly = 0) { worlds.send("account", any()) }

        saveQueue.run()
        assertEquals("new", saved["bob"]?.password)
        verify(exactly = 1) { worlds.send("account", "bob") }
    }

    @Test
    fun `Other worlds are told of a player who is logging out once they're saved`() = runTest {
        val worlds: Worlds = mockk(relaxed = true)
        saveQueue = SaveQueue(files, scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)), worlds = worlds)
        storage = AccountStorage(OfflineStorage(files), saveQueue, definitions, UnconfinedTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler), worlds)
        val player = login()

        // Password resets log players out themselves
        val reset: suspend (Player) -> Unit = {
            it.passwordHash = "new"
            it["logged_out"] = true
        }
        assertTrue(storage.edit("bob", reset, password))
        verify(exactly = 0) { worlds.send("account", any()) }

        saveQueue.save(player)
        player["logout_saved"] = true
        saveQueue.run()
        assertEquals("new", saved["bob"]?.password)
        verify(exactly = 1) { worlds.send("account", "bob") }
        verify(exactly = 1) { worlds.release("bob") }
    }

    @Test
    fun `Offline edits of an account happen one at a time`() {
        val offline = OfflineStorage(object : Storage by files {
            override fun load(accountName: String) = files.load(accountName).also { Thread.sleep(1) }
        })
        val threads = List(20) { i -> thread { offline.edit("bob") { it.copy(friends = it.friends + ("friend$i" to ClanRank.Friend)) } } }
        threads.forEach { it.join() }

        assertEquals(20, saved["bob"]?.friends?.size)
    }

    @Test
    fun `Pending save is edited instead of storage`() = runTest {
        saveQueue.save(Player(accountName = "bob", passwordHash = "old"))

        assertTrue(storage.edit("bob", none, password))

        assertEquals("old", saved["bob"]?.password)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
        saveQueue.run()
        assertEquals("new", saved["bob"]?.password)
        assertEquals(1, writes)
    }

    @Test
    fun `Player logging in during the write is edited too`() = runTest {
        onSave = { login() }

        assertTrue(storage.edit("bob", { it.passwordHash = "new" }, password))

        assertEquals("new", online?.passwordHash)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
        assertTrue(saveQueue.saving("bob"))
    }

    @Test
    fun `Player logging out during the write has their pending save edited`() = runTest {
        onSave = { saveQueue.save(Player(accountName = "bob", passwordHash = "old")) }

        assertTrue(storage.edit("bob", none, password))

        saveQueue.run()
        assertEquals("new", saved["bob"]?.password)
        assertEquals("new", definitions.getByAccount("bob")?.passwordHash)
        assertEquals(2, writes)
    }

    @Test
    fun `Display name change updates the definition`() = runTest {
        assertTrue(storage.edit("bob", none) { it.copy(variables = it.variables + ("display_name" to "Bobby")) })

        assertNull(definitions.get("Bob"))
        assertEquals("bob", definitions.get("Bobby")?.accountName)
        assertEquals("Bob", definitions.getByAccount("bob")?.previousName)
        assertEquals("Bobby", definitions.getByAccount("bob")?.displayName)
    }

    @Test
    fun `Online display name change updates the definition`() = runTest {
        val player = login()

        assertTrue(storage.edit("bob", { it.name = "Bobby" }) { fail("Player is online") })

        assertEquals("bob", definitions.get("Bobby")?.accountName)
        assertEquals("Bob", definitions.getByAccount("bob")?.previousName)
        assertEquals("Bobby", player.name)
    }

    @Test
    fun `Unknown account is not found`() = runTest {
        assertFalse(storage.edit("alice", none, password))
        saved.remove("bob")
        assertFalse(storage.edit("bob", none, password))

        assertEquals("old", definitions.getByAccount("bob")?.passwordHash)
        assertEquals(0, writes)
    }

    @Test
    fun `Account name is matched by definition`() = runTest {
        assertTrue(storage.edit("BOB", none, password))

        assertEquals("new", saved["bob"]?.password)
    }

    @Test
    fun `Failed edit leaves the account unchanged`() = runTest {
        assertThrows<IllegalStateException> { storage.edit("bob", none) { error("refused") } }
        val player = login()
        assertThrows<IllegalStateException> { storage.edit("bob", { error("refused") }, password) }

        assertEquals("old", saved["bob"]?.password)
        assertEquals("old", player.passwordHash)
        assertEquals("old", definitions.getByAccount("bob")?.passwordHash)
        assertFalse(saveQueue.saving("bob"))
    }

    private fun login(): Player {
        val player = Player(accountName = "bob", passwordHash = "old", index = Players.index()!!)
        player["display_name"] = "Bob"
        Players.add(player)
        online = player
        return player
    }

    private fun save(name: String, variables: Map<String, Any>) = PlayerSave(name, "old", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), variables, emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())
}

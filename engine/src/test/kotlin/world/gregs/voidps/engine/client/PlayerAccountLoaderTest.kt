package world.gregs.voidps.engine.client

import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.BooleanValues
import world.gregs.voidps.engine.client.variable.StringValues
import world.gregs.voidps.engine.data.*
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
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.script.KoinMock
import world.gregs.voidps.network.Response
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.ConnectionQueue
import world.gregs.voidps.network.login.Registration
import world.gregs.voidps.network.login.protocol.encode.login
import world.gregs.voidps.network.login.registration.RegistrationResponse
import world.gregs.voidps.type.Tile
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
internal class PlayerAccountLoaderTest : KoinMock() {

    private lateinit var queue: ConnectionQueue
    private lateinit var storage: Storage
    private lateinit var saveQueue: SaveQueue
    private lateinit var accounts: AccountManager
    private lateinit var definitions: AccountDefinitions
    private lateinit var loader: PlayerAccountLoader
    private val lobbyStorage: LobbyStorage = mockk(relaxed = true)
    private var playerSave: PlayerSave? = null
    private val saved = mutableMapOf<String, PlayerSave>()
    private val stored = mutableMapOf<String, AccountDefinition>()
    private var createResult: Boolean? = null
    private var createException: Exception? = null

    @BeforeEach
    fun setup() {
        playerSave = null
        saved.clear()
        stored.clear()
        createResult = null
        createException = null
        Settings.load(mapOf("accounts.registration" to "true", "development.accountCreation" to "false"))
        VariableDefinitions.set(
            mapOf(
                "display_name" to VariableDefinition.CustomVariableDefinition(StringValues, null, persistent = true),
                "choose_name" to VariableDefinition.CustomVariableDefinition(BooleanValues, null, persistent = true),
            ),
        )
        queue = mockk(relaxed = true)
        storage = object : Storage {
            override fun names(): Map<String, AccountDefinition> = emptyMap()

            override fun name(accountName: String): AccountDefinition? = stored[accountName.lowercase()]

            override fun clans(): Map<String, Clan> = emptyMap()

            override fun save(accounts: List<PlayerSave>) {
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

            override fun create(account: PlayerSave): Boolean {
                createException?.let { throw it }
                createResult?.let { return it }
                if (saved.containsKey(account.name.lowercase())) {
                    return false
                }
                saved[account.name.lowercase()] = account
                return true
            }

            override fun exists(accountName: String): Boolean = saved.containsKey(accountName.lowercase())

            override fun load(accountName: String): PlayerSave? = playerSave

            override fun accounts(): List<PlayerSave> = listOfNotNull(playerSave)
        }
        saveQueue = SaveQueue(storage, scope = TestScope())
        definitions = AccountDefinitions(mutableMapOf("name" to AccountDefinition("accountName", "name", "", "hash")), mutableMapOf("accountname" to "name"))
        accounts = mockk(relaxed = true)
        // Mirrors AccountManager.create: an explicit display name, otherwise a placeholder for email accounts
        every { accounts.create(any(), any(), any()) } answers {
            Player(tile = Tile.EMPTY, accountName = firstArg(), passwordHash = secondArg()).apply {
                val displayName = thirdArg<String?>()
                if (displayName != null) {
                    this["display_name"] = displayName
                } else if ('@' in accountName) {
                    this["display_name"] = "Bob"
                    this["choose_name"] = true
                }
            }
        }
        loader = PlayerAccountLoader(queue, storage, accounts, saveQueue, definitions, UnconfinedTestDispatcher(), lobbyStorage)
    }

    @AfterEach
    fun teardown() {
        Lobby.clear()
    }

    @Test
    fun `Available when registration enabled and email unused`() {
        assertEquals(RegistrationResponse.SUCCESS, loader.available("bob@example.com"))
    }

    @Test
    fun `Refused when registration disabled`() = runTest {
        Settings.load(mapOf("accounts.registration" to "false"))

        assertEquals(RegistrationResponse.REFUSED, loader.available("bob@example.com"))
        assertEquals(RegistrationResponse.REFUSED, loader.create(Registration("bob@example.com", "hash", "localhost")))
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `Email in use when account definition exists`() {
        definitions.merge(mapOf("bob@example.com" to AccountDefinition("bob@example.com", "Bobby", "", "hash")), emptyMap()) { false }

        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.available("Bob@Example.com"))
    }

    @Test
    fun `Create persists the account and its definition`() = runTest {
        val response = loader.create(Registration("Bob.Smith@Example.com", "hash", "localhost"))

        assertEquals(RegistrationResponse.SUCCESS, response)
        val save = saved["bob.smith@example.com"]
        assertNotNull(save)
        assertEquals("bob.smith@example.com", save.name)
        assertEquals("hash", save.password)
        assertEquals("Bob", save.variables["display_name"])
        assertEquals(true, save.variables["choose_name"])
        assertEquals("Bob", definitions.getByAccount("bob.smith@example.com")?.displayName)
        assertEquals("bob.smith@example.com", definitions.get("Bob")?.accountName)
    }

    @Test
    fun `Create rejected when account already stored`() = runTest {
        saved["bob@example.com"] = PlayerSave("bob@example.com", "hash", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), emptyMap(), emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())

        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create(Registration("bob@example.com", "other", "localhost")))
        assertEquals("hash", saved["bob@example.com"]?.password)
        assertNull(definitions.getByAccount("bob@example.com"))
        assertNull(definitions.get("Bob"))
    }

    @Test
    fun `Create unavailable when storage throws`() = runTest {
        createException = IllegalStateException("disk full")

        val response = loader.create(Registration("bob@example.com", "hash", "localhost"))

        assertEquals(RegistrationResponse.UNAVAILABLE, response)
        assertNull(definitions.getByAccount("bob@example.com"))
    }

    @Test
    fun `Second create for same email is rejected`() = runTest {
        assertEquals(RegistrationResponse.SUCCESS, loader.create(Registration("bob@example.com", "hash", "localhost")))

        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create(Registration("bob@example.com", "other", "localhost")))
        assertEquals("hash", saved["bob@example.com"]?.password)
    }

    @Test
    fun `Username create uses the name as display name`() = runTest {
        val response = loader.create("Bob", "hash", displayName = null, hostname = "localhost")

        assertEquals(RegistrationResponse.SUCCESS, response)
        val save = saved["bob"]
        assertNotNull(save)
        assertEquals("Bob", save.name)
        assertNull(save.variables["display_name"])
        assertNull(save.variables["choose_name"])
        assertEquals("Bob", definitions.get("bob")?.accountName)
        assertEquals("Bob", definitions.getByAccount("bob")?.displayName)
    }

    @Test
    fun `Email create with explicit display name skips choosing`() = runTest {
        val response = loader.create("Bob@Example.com", "hash", displayName = "Bobcat", hostname = "localhost")

        assertEquals(RegistrationResponse.SUCCESS, response)
        val save = saved["bob@example.com"]
        assertNotNull(save)
        assertEquals("bob@example.com", save.name)
        assertEquals("Bobcat", save.variables["display_name"])
        assertNull(save.variables["choose_name"])
        assertEquals("bob@example.com", definitions.get("Bobcat")?.accountName)
    }

    @Test
    fun `Direct create ignores the client registration setting`() = runTest {
        Settings.load(mapOf("accounts.registration" to "false"))

        assertEquals(RegistrationResponse.SUCCESS, loader.create("Bob", "hash", displayName = null, hostname = "localhost"))
    }

    @Test
    fun `Create rejected when display name is taken`() = runTest {
        definitions.merge(mapOf("other" to AccountDefinition("other", "Bobcat", "", "hash")), emptyMap()) { false }

        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("bob@example.com", "hash", displayName = "bobcat", hostname = "localhost"))
        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("Bobcat", "hash", displayName = null, hostname = "localhost"))
        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("bob@example.com", "hash", displayName = "Other", hostname = "localhost"))
        assertTrue(saved.isEmpty())
        assertNull(definitions.getByAccount("bob@example.com"))
    }

    @Test
    fun `Get password`() {
        assertEquals("hash", loader.password("accountName"))
        assertNull(loader.password("name2"))
    }

    @Test
    fun `Successful login`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = PlayerSave("name", "hash", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), emptyMap(), emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())
        coEvery { queue.await() } just Runs

        val instructions = loader.load(client, "name", "hash", 2)
        assertNotNull(instructions)
    }

    @Test
    fun `Can't login if banned`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = PlayerSave("name", "hash", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), mapOf("banned_until" to Int.MAX_VALUE), emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())

        val instructions = loader.load(client, "name", "hash", 2)
        assertNull(instructions)
        coVerify { client.disconnect(Response.ACCOUNT_DISABLED) }
    }

    @Test
    fun `Can login once ban expires`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = PlayerSave("name", "hash", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), mapOf("banned_until" to 1), emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())
        coEvery { queue.await() } just Runs

        val instructions = loader.load(client, "name", "hash", 2)
        assertNotNull(instructions)
    }

    @Test
    fun `Login waits for the account to be saved`() = runTest {
        saveQueue = SaveQueue(storage, scope = backgroundScope)
        loader = PlayerAccountLoader(queue, storage, accounts, saveQueue, definitions, UnconfinedTestDispatcher(testScheduler), lobbyStorage)
        playerSave = save()
        saveQueue.save(Player(accountName = "name"))
        every { accounts.index(any()) } returns true
        val client: Client = mockk(relaxed = true)
        backgroundScope.launch {
            delay(1200)
            saveQueue.run()
        }

        assertNotNull(loader.load(client, "name", "hash", 2))

        assertFalse(saveQueue.saving("name"))
        assertTrue(testScheduler.currentTime >= 1200)
        coVerify(exactly = 0) { client.disconnect(any()) }
    }

    @Test
    fun `Can't login if account is still being saved`() = runTest {
        saveQueue.save(Player(accountName = "name"))
        val client: Client = mockk(relaxed = true)

        assertNull(loader.load(client, "name", "hash", 2))
        assertNull(loader.loadLobby(client, "name", "hash"))

        coVerify(exactly = 2) { client.disconnect(Response.TRANSFERRING_PROFILE, any()) }
    }

    @Test
    fun `Account isn't loaded while another world is using it`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Online

        assertNull(loader.load(client, "name", "hash", 2))
        assertNull(loader.loadLobby(client, "name", "hash"))

        coVerify(exactly = 2) { client.disconnect(Response.ACCOUNT_ONLINE) }
        verify(exactly = 0) { worlds.release(any()) }
    }

    @Test
    fun `Login waits for another world to save the account`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returnsMany listOf(Worlds.Claim.Online, Worlds.Claim.Leaving, Worlds.Claim.Leaving, Worlds.Claim.Granted)

        assertNotNull(loader.loadLobby(client, "name", "hash"))
    }

    @Test
    fun `Client is told to try again when another world is slow to save the account`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Leaving

        assertNull(loader.load(client, "name", "hash", 2))

        coVerify { client.disconnect(Response.TRANSFERRING_PROFILE, 0) }
    }

    @Test
    fun `Account is released when it can't be used`() = runTest {
        playerSave = save(mapOf("banned_until" to Int.MAX_VALUE))
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted

        assertNull(loader.load(client, "name", "hash", 2))
        assertNull(loader.loadLobby(client, "name", "hash"))

        verify(exactly = 2) { worlds.release("name") }
    }

    @Test
    fun `Account is released when loading fails`() = runTest {
        storage = object : Storage by storage {
            override fun load(accountName: String) = throw IOException("Connection lost")
        }
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted

        assertFailsWith<IOException> { loader.load(client, "name", "hash", 2) }
        assertFailsWith<IOException> { loader.loadLobby(client, "name", "hash") }

        verify(exactly = 2) { worlds.release("name") }
        assertTrue(locks.tryLock("name"))
    }

    @Test
    fun `Other worlds are told about accounts created by logging in`() = runTest {
        Settings.load(mapOf("development.accountCreation" to "true"))
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("Newbie") } returns Worlds.Claim.Granted

        assertNotNull(loader.load(client, "Newbie", "hash", 2))

        assertEquals("Newbie", saved["newbie"]?.name)
        verify(exactly = 1) { worlds.send("account", "Newbie") }
    }

    @Test
    fun `Account registered while logging in with its name isn't replaced`() = runTest {
        Settings.load(mapOf("development.accountCreation" to "true"))
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("Newbie") } returns Worlds.Claim.Granted
        createResult = false

        assertNull(loader.load(client, "Newbie", "hash", 2))

        coVerify { client.disconnect(Response.COULD_NOT_COMPLETE_LOGIN) }
        coVerify(exactly = 0) { queue.await() }
        verify { worlds.release("Newbie") }
    }

    @Test
    fun `Password changed by another world while waiting is refused`() = runTest {
        playerSave = save().copy(password = "new")
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted

        assertNull(loader.load(client, "name", "hash", 2))
        assertNull(loader.loadLobby(client, "name", "hash"))

        coVerify(exactly = 2) { client.disconnect(Response.INVALID_CREDENTIALS) }
        verify(exactly = 2) { worlds.release("name") }
    }

    @Test
    fun `Names used on another world aren't given to new accounts`() = runTest {
        val worlds = shareAccounts()
        coEvery { worlds.reserveName("Bob", any()) } returns false
        coEvery { worlds.reserveName("Bob2", any()) } returns false

        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("Bob", "hash", displayName = null, hostname = "localhost"))
        assertNull(definitions.getByAccount("bob"))
        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("jim@example.com", "hash", displayName = "Bob", hostname = "localhost"))
        assertTrue(saved.isEmpty())

        assertEquals(RegistrationResponse.SUCCESS, loader.create("bob@example.com", "hash", displayName = null, hostname = "localhost"))
        assertEquals("Bob3", saved["bob@example.com"]?.variables?.get("display_name"))
        assertEquals("bob@example.com", definitions.get("Bob3")?.accountName)
        assertNull(definitions.get("Bob"))
    }

    @Test
    fun `Name is given up when an account couldn't be created`() = runTest {
        val worlds = shareAccounts()
        createResult = false
        assertEquals(RegistrationResponse.EMAIL_IN_USE, loader.create("jim@example.com", "hash", displayName = "Max", hostname = "localhost"))
        createException = IOException("Connection lost")
        assertEquals(RegistrationResponse.UNAVAILABLE, loader.create("jim@example.com", "hash", displayName = "Max", hostname = "localhost"))

        coVerify(exactly = 2) { worlds.releaseName("Max", "jim@example.com") }
        assertNull(definitions.get("Max"))
    }

    @Test
    fun `Account another world is changing repeatedly ends up with the last change`() = runBlocking {
        val reads = AtomicInteger()
        val reading = AtomicInteger()
        var overlapped = false
        storage = object : Storage by storage {
            override fun name(accountName: String): AccountDefinition {
                overlapped = overlapped || reading.incrementAndGet() > 1
                val read = reads.incrementAndGet()
                // Earlier reads take longer
                Thread.sleep(20L * (5 - read))
                reading.decrementAndGet()
                return AccountDefinition("jim", "Name$read", "", "hash$read")
            }
        }
        shareAccounts()

        List(4) { launch(Dispatchers.Default) { loader.refresh("jim") } }.joinAll()

        assertFalse(overlapped)
        assertEquals("Name4", definitions.getByAccount("jim")?.displayName)
    }

    @Test
    fun `Slow claim is still used`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } coAnswers {
            delay(3000)
            Worlds.Claim.Granted
        }

        assertNotNull(loader.loadLobby(client, "name", "hash"))
        verify(exactly = 0) { worlds.release(any()) }
    }

    @Test
    fun `Login waits for the account to be edited`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted
        locks.lock("name")

        assertNull(loader.loadLobby(client, "name", "hash"))
        coVerify(exactly = 0) { worlds.claim(any()) }
        coVerify { client.disconnect(Response.TRANSFERRING_PROFILE, 0) }

        launch {
            delay(200)
            locks.unlock("name")
        }
        assertNotNull(loader.loadLobby(client, "name", "hash"))
    }

    @Test
    fun `Session isn't given up by leaving the lobby until the account was edited`() = runTest {
        playerSave = save()
        val leave = slot<suspend () -> Unit>()
        val client: Client = mockk(relaxed = true)
        every { client.onDisconnecting(capture(leave)) } just Runs
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted
        loader.loadLobby(client, "name", "hash")
        locks.lock("name")

        val left = launch { leave.captured() }
        delay(500)
        // Known to the world they might be logging in to while they're saved
        verify(exactly = 1) { worlds.leaving("name") }
        verify(exactly = 0) { worlds.release(any()) }

        locks.unlock("name")
        left.join()
        verify(exactly = 1) { worlds.release("name") }
    }

    private val locks = AccountLocks()

    private fun shareAccounts(): Worlds {
        val worlds: Worlds = mockk(relaxed = true)
        every { worlds.shared } returns true
        every { worlds.list() } returns worldList()
        coEvery { worlds.reserveName(any(), any()) } returns true
        loader = PlayerAccountLoader(queue, storage, accounts, saveQueue, definitions, UnconfinedTestDispatcher(), lobbyStorage, worlds, locks)
        return worlds
    }

    @Test
    fun `Login waits for changes made in the lobby`() = runTest {
        playerSave = save()
        val client: Client = mockk(relaxed = true)

        loader.load(client, "name", "hash", 2)

        coVerify { lobbyStorage.await("name") }
    }

    @Test
    fun `Name typed in a different case waits for the same account`() = runTest {
        definitions.add(Player(accountName = "name"))
        saveQueue.save(Player(accountName = "name"))
        playerSave = save()
        val client: Client = mockk(relaxed = true)

        assertNull(loader.load(client, "Name", "hash", 2))
        assertNull(loader.loadLobby(client, "NAME", "hash"))

        coVerify(exactly = 2) {
            lobbyStorage.await("name")
            client.disconnect(Response.TRANSFERRING_PROFILE, 0)
        }
    }

    @Test
    fun `Player with another account's name goes by their own until they pick another`() = runTest {
        definitions.merge(mapOf("bob" to AccountDefinition("bob", "bob", "", "hash"), "name" to AccountDefinition("name", "Bob", "", "hash")), emptyMap()) { false }
        definitions.remove("accountName")
        playerSave = save().copy(variables = mapOf("display_name" to "Bob"))

        assertNotNull(loader.loadLobby(mockk(relaxed = true), "name", "hash"))

        val player = Lobby.findByAccount("name")!!
        assertEquals("Name", player.name)
        assertTrue(player["choose_name", false])
        assertEquals("name", definitions.get("Name")?.accountName)
        assertEquals("bob", definitions.get("Bob")?.accountName)
    }

    @Test
    fun `Name given up on another world is kept by its new owner`() = runTest {
        definitions.remove("accountName")
        definitions.merge(mapOf("bob" to AccountDefinition("bob", "bob", "", "hash"), "name" to AccountDefinition("name", "Bob", "", "hash")), emptyMap()) { false }
        playerSave = save().copy(variables = mapOf("display_name" to "Bob"))
        val worlds = shareAccounts()
        coEvery { worlds.claim("name") } returns Worlds.Claim.Granted
        stored["bob"] = AccountDefinition("bob", "Robert", "bob", "hash")
        stored["name"] = AccountDefinition("name", "Bob", "", "hash")

        assertNotNull(loader.loadLobby(mockk(relaxed = true), "name", "hash"))

        val player = Lobby.findByAccount("name")!!
        assertEquals("Bob", player.name)
        assertFalse(player["choose_name", false])
        assertEquals("name", definitions.get("Bob")?.accountName)
        assertEquals("bob", definitions.get("Robert")?.accountName)
    }

    @Test
    fun `Lobby login doesn't enter the world`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = save()

        assertNotNull(loader.loadLobby(client, "name", "hash"))

        assertNotNull(Lobby.find("name"))
        assertNull(Players.find("name"))
        verify(exactly = 0) {
            accounts.index(any())
            accounts.spawn(any(), any())
        }
        coVerify(exactly = 0) { queue.await() }
    }

    @Test
    fun `Lobby rejects banned accounts`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = save(mapOf("banned_until" to Int.MAX_VALUE))

        assertNull(loader.loadLobby(client, "name", "hash"))

        coVerify { client.disconnect(Response.ACCOUNT_DISABLED) }
    }

    @Test
    fun `Account registered while its name was used to log in can't be entered`() = runTest {
        val client: Client = mockk(relaxed = true)
        playerSave = save()
        definitions.add(Player(accountName = "name", passwordHash = "hash"))

        assertNull(loader.loadLobby(client, "name", "typed"))
        assertNull(loader.load(client, "name", "typed", 2))

        coVerify(exactly = 2) { client.disconnect(Response.INVALID_CREDENTIALS) }
        assertNull(Lobby.find("name"))
    }

    @Test
    fun `Password changed in storage without a reload is followed later`() = runTest {
        playerSave = save().copy(password = "changed")
        definitions.add(Player(accountName = "name", passwordHash = "hash"))

        assertNotNull(loader.loadLobby(mockk(relaxed = true), "name", "hash"))
    }

    @Test
    fun `Lobby rejects unknown accounts when creation is disabled`() = runTest {
        val client: Client = mockk(relaxed = true)

        assertNull(loader.loadLobby(client, "name", "hash"))

        coVerify { client.disconnect(Response.INVALID_CREDENTIALS) }
        assertTrue(saved.isEmpty())
    }

    private fun save(variables: Map<String, Any> = emptyMap()) = PlayerSave("name", "hash", Tile.EMPTY, intArrayOf(), emptyList(), intArrayOf(), true, intArrayOf(), intArrayOf(), variables, emptyMap(), emptyMap(), emptyList(), arrayOf(), emptyList(), emptyMap(), emptyMap(), emptyList())

    @Test
    fun `Connect initiates and awaits spawn`() = runTest {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.LoginEncoderKt")
        val client: Client = mockk(relaxed = true)
        val player = Player(index = 4, accountName = "name", passwordHash = "\$2a\$10\$cPB7bqICWrOILrWnXuYNDu1EsbZal9AjxYMbmpMOtI1kwruazGiby", variables = mutableMapOf("display_name" to "name"))
        coEvery { queue.await() } just Runs
        every { accounts.index(any()) } returns true

        loader.connect(player, client, 2)

        coVerify {
            queue.await()
            client.login("name", 4, 0, member = false, membersWorld = false)
            accounts.spawn(player, client)
        }
    }

    @Test
    fun `Can't login while an earlier session is still in the world`() = runTest {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.LoginEncoderKt")
        mockkObject(Players)
        val client: Client = mockk(relaxed = true)
        val ghost = Player(index = 7, accountName = "name")
        every { Players.findByAccount("name") } returns ghost
        try {
            val player = Player(index = 4, accountName = "name", variables = mutableMapOf("display_name" to "name"))
            every { accounts.index(any()) } returns true

            loader.connect(player, client, 2)

            coVerify {
                accounts.logout(ghost, safely = false)
                client.disconnect(Response.ACCOUNT_ONLINE)
            }
            coVerify(exactly = 0) { accounts.spawn(player, client) }
        } finally {
            unmockkObject(Players)
        }
    }

    @Test
    fun `World full`() = runTest {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.LoginEncoderKt")
        val client: Client = mockk(relaxed = true)
        val player = Player(index = 4, accountName = "name", passwordHash = "\$2a\$10\$cPB7bqICWrOILrWnXuYNDu1EsbZal9AjxYMbmpMOtI1kwruazGiby", variables = mutableMapOf("display_name" to "name"))
        every { accounts.index(player) } returns false

        loader.connect(player, client, 2)

        coVerify {
            client.disconnect(Response.WORLD_FULL)
        }
    }
}

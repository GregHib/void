package world.gregs.voidps.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.SharedPlayer
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.Worlds.Claim
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.network.login.protocol.encode.WorldListing
import world.gregs.voidps.type.Tile
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatabaseWorldsTest : DatabaseTest {

    private val worlds = mutableListOf<DatabaseWorlds>()
    private val present = mutableMapOf<Int, Set<String>>()
    private val saving = mutableSetOf<String>()

    @AfterEach
    fun stop() {
        worlds.forEach { it.stop() }
    }

    @Test
    fun `Only one world can use an account`() = runBlocking {
        val first = world(1)
        val second = world(2)

        assertEquals(Claim.Granted, first.claim("Bob"))
        assertEquals(Claim.Online, second.claim("bob"))
        assertEquals(Claim.Held, first.claim("bob"))

        first.release("bob")

        assertEquals(Claim.Granted, eventually { second.claim("bob").takeIf { it != Claim.Online } })
        assertEquals(Claim.Online, first.claim("bob"))
    }

    @Test
    fun `Only one of many claims at once succeeds`() = runBlocking {
        val first = world(1)
        val second = world(2)

        for (i in 0 until 20) {
            val claims = listOf(first, second).map { async(Dispatchers.Default) { it.claim("player$i") } }.awaitAll()
            assertEquals(1, claims.count { it == Claim.Granted }, "$claims")
        }
    }

    @Test
    fun `Account can't be loaded elsewhere until it's saved`() = runBlocking {
        val first = world(1)
        val second = world(2)
        first.claim("bob")
        DatabaseStorage(1).save(listOf(save("bob", Tile(1, 1))))

        first.leaving("bob")
        assertEquals(Claim.Leaving, eventually { second.claim("bob").takeIf { it != Claim.Online } })

        DatabaseStorage(1).save(listOf(save("bob", Tile(2, 2))))
        first.release("bob")
        assertEquals(Claim.Granted, eventually { second.claim("bob").takeIf { it != Claim.Leaving } })
        assertEquals(Tile(2, 2), DatabaseStorage(2).load("bob")!!.tile)
    }

    @Test
    fun `World which stopped responding loses its accounts and can't save them`() = runBlocking<Unit> {
        val first = world(1)
        val second = world(2)
        val kicked = CopyOnWriteArrayList<String>()
        first.receive("kick") { kicked.addAll(it) }
        first.claim("bob")
        first.claim("jim")
        present[1] = setOf("bob", "jim")
        DatabaseStorage(1).save(listOf(save("bob", Tile(1, 1)), save("jim", Tile(1, 1))))
        silence(1)

        assertEquals(Claim.Granted, second.claim("bob"))
        DatabaseStorage(2).save(listOf(save("bob", Tile(2, 2))))
        DatabaseStorage(1).save(listOf(save("bob", Tile(3, 3)), save("jim", Tile(3, 3))))

        assertEquals(Tile(2, 2), DatabaseStorage(1).load("bob")!!.tile)
        assertEquals(Tile(3, 3), DatabaseStorage(1).load("jim")!!.tile)

        second.release("bob")
        eventually { Unit.takeIf { transaction { SessionsTable.selectAll().count() } == 1L } }
        DatabaseStorage(1).save(listOf(save("bob", Tile(3, 3))))
        assertEquals(Tile(2, 2), DatabaseStorage(1).load("bob")!!.tile)

        first.heartbeat()
        assertEquals(listOf("bob"), kicked.toList())
    }

    @Test
    fun `Bots are saved without being claimed`() {
        val name = world(1).botAccount("Bob")
        DatabaseStorage(1).save(listOf(save(name), save("shared_bot_2:Bob")))

        assertEquals(name, DatabaseStorage(1).load(name)?.name)
        assertNull(DatabaseStorage(1).load("shared_bot_2:Bob"))
    }

    @Test
    fun `World with different settings can't join`() {
        world(1)
        val error = assertThrows<IllegalStateException> { world(2, mapOf("rate" to "2.0", "keys" to "a")) }
        assertTrue("rate" in error.message!!)
        assertFalse("keys" in error.message!!)

        silence(1)
        world(3, mapOf("rate" to "2.0", "keys" to "a"))
    }

    @Test
    fun `Restarted world gives up its old sessions`() = runBlocking {
        world(1).claim("bob")
        val second = world(2)
        assertEquals(Claim.Online, second.claim("bob"))

        silence(1)
        world(1)

        assertEquals(Claim.Granted, second.claim("bob"))
    }

    @Test
    fun `World already running can't be started again`() = runBlocking {
        val first = world(1)
        first.claim("bob")

        assertThrows<IllegalStateException> { world(1) }
        assertEquals(Claim.Held, first.claim("bob"))

        first.stop()
        assertEquals(Claim.Granted, eventually { runCatching { world(1) }.getOrNull() }.claim("bob"))
    }

    @Test
    fun `Sessions nobody is using are given up`() = runBlocking {
        val world = world(1)
        world.claim("bob")
        world.claim("jim")
        world.claim("sam")
        present[1] = setOf("jim")
        saving.add("sam")
        world.heartbeat()
        assertEquals(1, world.world("bob"))

        transaction { SessionsTable.update { it[since] = 0 } }
        world.heartbeat()

        assertNull(world.world("bob"))
        assertEquals(1, world.world("jim"))
        assertEquals(1, world.world("sam"))
    }

    @Test
    fun `Worlds list each other`() = runBlocking {
        val first = world(1)
        world(2)
        first.heartbeat()
        assertEquals(listOf(1, 2), first.list().map { it.id }.sorted())

        silence(2)
        first.heartbeat()
        assertEquals(mapOf(1 to true, 2 to false), first.list().associate { it.id to it.online })

        worlds.last().heartbeat()
        first.heartbeat()
        assertEquals(mapOf(1 to true, 2 to true), first.list().associate { it.id to it.online })
    }

    @Test
    fun `Stopped worlds are listed as offline until they've been gone for a week`() = runBlocking {
        val first = world(1)
        val second = world(2)
        second.claim("bob")

        second.stop()
        first.heartbeat()
        assertEquals(mapOf(1 to true, 2 to false), first.list().associate { it.id to it.online })
        assertEquals(Claim.Granted, first.claim("bob"))

        val week = TimeUnit.DAYS.toMillis(7)
        transaction { WorldsTable.update({ WorldsTable.id eq 2 }) { it[heartbeat] = System.currentTimeMillis() - week } }
        first.heartbeat()
        assertEquals(listOf(1), first.list().map { it.id })
    }

    @Test
    fun `Messages reach the worlds they're for`() = runBlocking {
        val received = (1..3).associateWith { CopyOnWriteArrayList<List<String>>() }
        val worlds = (1..3).map { id -> world(id).also { it.receive("test") { args -> received.getValue(id).add(args) } } }
        listening(3)

        worlds[0].send("test", "it's", "everyone")
        worlds[0].send("test", "only 3", world = 3)

        eventually { Unit.takeIf { received.getValue(3).size == 2 } }
        assertEquals(listOf(listOf("it's", "everyone"), listOf("only 3")), received.getValue(3).toList())
        assertEquals(listOf(listOf("it's", "everyone")), received.getValue(2).toList())
        assertTrue(received.getValue(1).isEmpty())
    }

    @Test
    fun `Players are shared with other worlds until they leave`() = runBlocking {
        val first = world(1)
        val changes = CopyOnWriteArrayList<Pair<String, SharedPlayer?>>()
        world(2, changed = { account, player -> changes.add(account to player) })
        listening(2)
        val player = SharedPlayer("bob", 1, lobby = false, mapOf("display_name" to "B=b", "clan_name" to ""), mapOf("jim" to ClanRank.Captain), listOf("sam"), "jim")

        first.claim("bob")
        first.share(player)
        eventually { Unit.takeIf { changes.size == 1 } }
        first.share(player.copy(channel = ""))
        eventually { Unit.takeIf { changes.size == 2 } }
        first.release("bob")
        eventually { Unit.takeIf { changes.size == 3 } }

        assertEquals(listOf("bob" to player, "bob" to player.copy(channel = ""), "bob" to null), changes.toList())
    }

    @Test
    fun `Players who couldn't be shared are shared with the next heartbeat`() = runBlocking<Unit> {
        val first = world(1)
        val changes = CopyOnWriteArrayList<Pair<String, SharedPlayer?>>()
        world(2, changed = { account, player -> changes.add(account to player) })
        listening(2)
        val player = SharedPlayer("Bob", 1, lobby = false, mapOf("private_status" to "on"), emptyMap(), emptyList(), "")
        first.claim("Bob")
        first.claim("jim")
        present[1] = setOf("bob")

        transaction { exec("ALTER TABLE shared_world_sessions RENAME TO unavailable") }
        first.share(player)
        first.share(player.copy(channel = "jim"))
        first.share(player.copy(account = "jim"))
        first.release("jim")
        delay(500)
        transaction { exec("ALTER TABLE unavailable RENAME TO shared_world_sessions") }
        assertTrue(changes.isEmpty())

        first.heartbeat()
        eventually { Unit.takeIf { changes.isNotEmpty() } }
        first.heartbeat()
        delay(200)
        assertEquals(listOf<Pair<String, SharedPlayer?>>("bob" to player.copy(account = "bob", channel = "jim")), changes.toList())
    }

    @Test
    fun `Players already on other worlds are known when joining`() = runBlocking {
        val first = world(1)
        val player = SharedPlayer("bob", 1, lobby = true, mapOf("previous_name" to ""), emptyMap(), emptyList(), "")
        first.claim("bob")
        first.claim("jim") // Hasn't entered yet
        first.share(player)
        eventually { Unit.takeIf { transaction { SessionsTable.selectAll().any { it[SessionsTable.lobby] } } } }
        val changes = CopyOnWriteArrayList<Pair<String, SharedPlayer?>>()

        val second = world(2, changed = { account, shared -> changes.add(account to shared) })
        assertEquals(listOf<Pair<String, SharedPlayer?>>("bob" to player), changes.toList())

        silence(1)
        second.heartbeat()
        assertEquals("bob" to null, changes.last())
    }

    @Test
    fun `Names are only given to one account`() = runBlocking<Unit> {
        val first = world(1)
        val second = world(2)
        first.claim("saved")
        DatabaseStorage(1).save(listOf(save("saved").copy(variables = mapOf("display_name" to "Shown")), save(first.botAccount("Robot")).copy(variables = mapOf("display_name" to "Robot"))))

        for (i in 0 until 20) {
            val given = listOf(first to "a$i", second to "b$i").map { (world, account) -> async(Dispatchers.Default) { world.reserveName("Name$i", account) } }.awaitAll()
            assertEquals(1, given.count { it }, "$given")
        }
        assertFalse(first.reserveName("SHOWN", "bob"))
        assertFalse(second.reserveName("Saved", "bob"))
        assertTrue(first.reserveName("shown", "Saved"))
        assertTrue(first.reserveName("robot", "bob"))

        assertFalse(second.reserveName("Robot", "jim"))
        assertTrue(first.reserveName("Other", "bob"))
        assertTrue(second.reserveName("Robot", "jim"))
    }

    @Test
    fun `Name which was given up can be used by someone else`() = runBlocking<Unit> {
        val first = world(1)
        val second = world(2)
        assertTrue(first.reserveName("Max", "bob"))

        second.releaseName("Max", "jim")
        assertFalse(second.reserveName("Max", "jim"))

        first.releaseName("max", "Bob")
        assertTrue(second.reserveName("Max", "jim"))
    }

    @Test
    fun `Names can be asked for and given up at the same time`() = runBlocking<Unit> {
        val worlds = listOf(world(1), world(2))
        val asked = List(4) { i ->
            async(Dispatchers.Default) {
                repeat(25) {
                    if (worlds[i % 2].reserveName("Max", "account$i")) {
                        worlds[i % 2].releaseName("Max", "account$i")
                    }
                }
            }
        }
        asked.awaitAll()
    }

    @Test
    fun `Editing an account which is leaving doesn't keep or give up its session`() = runBlocking {
        val first = world(1)
        val second = world(2)
        first.claim("bob")
        first.leaving("bob")
        eventually { second.claim("bob").takeIf { it == Claim.Leaving } }

        assertEquals(Claim.Held, first.claim("bob", edit = true))
        assertEquals(Claim.Leaving, second.claim("bob"))

        assertEquals(Claim.Granted, first.claim("bob"))
        assertEquals(Claim.Online, second.claim("bob"))
    }

    @Test
    fun `Told when messages could have been missed`() = runBlocking {
        val missed = AtomicInteger()
        val world = create(1)
        world.receive(Worlds.MISSED) { missed.incrementAndGet() }
        start(world)
        // Accounts could have changed between loading them and listening
        eventually { Unit.takeIf { missed.get() == 1 } }

        transaction { exec("SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE application_name LIKE 'world % messages'") {} }

        eventually { Unit.takeIf { missed.get() == 2 } }
    }

    @Test
    fun `Failed logins on every world count together`() {
        val first = world(1).loginAttempts()
        val second = world(2).loginAttempts()
        repeat(2) { first.failed("bob", "1.1.1.1") }
        repeat(2) { second.failed("Bob", "1.1.1.1") }
        assertFalse(first.blocked("bob", "2.2.2.2"))

        first.failed("bob", "1.1.1.1")
        assertTrue(second.blocked("bob", "2.2.2.2"))
        assertFalse(second.blocked("jim", "1.1.1.1"))

        second.succeeded("bob")
        assertFalse(first.blocked("bob", "2.2.2.2"))
        repeat(15) { first.failed("name$it", "1.1.1.1") }
        assertTrue(second.blocked("jim", "1.1.1.1"))
    }

    private fun world(id: Int, settings: Map<String, String> = mapOf("rate" to "1.0", "keys" to "a"), changed: (String, SharedPlayer?) -> Unit = { _, _ -> }) = create(id, settings).also {
        it.changed(changed)
        start(it)
    }

    private fun start(world: DatabaseWorlds) {
        world.start()
        worlds.add(world)
    }

    private fun create(id: Int, settings: Map<String, String> = mapOf("rate" to "1.0", "keys" to "a")) = DatabaseWorlds(
        worldId = id,
        settings = settings,
        url = DatabaseTest.url,
        username = DatabaseTest.username,
        password = DatabaseTest.PASSWORD,
        game = Dispatchers.Default,
        listing = { WorldListing(id, 0) },
        present = { present[id] ?: emptySet() },
        saving = { it in saving },
    )

    private fun silence(id: Int) = transaction {
        WorldsTable.update({ WorldsTable.id eq id }) { it[heartbeat] = System.currentTimeMillis() - DatabaseWorlds.EXPIRY_MS }
    }

    private suspend fun listening(count: Int) = eventually {
        Unit.takeIf { transaction { exec("SELECT count(*) FROM pg_stat_activity WHERE application_name LIKE 'world % messages' AND query NOT LIKE '%advisory%'") { it.next() && it.getInt(1) >= count } }!! }
    }

    /**
     * Sessions are released and messages delivered in the background
     */
    private suspend fun <T : Any> eventually(block: suspend () -> T?): T = withTimeout(5_000) {
        var value = block()
        while (value == null) {
            delay(20)
            value = block()
        }
        value
    }

    private fun save(name: String, tile: Tile = Tile.EMPTY) = PlayerSave(name, "hash", tile, IntArray(25), emptyList(), IntArray(25) { 1 }, true, IntArray(7), IntArray(5), emptyMap(), emptyMap(), emptyMap<String, ClanRank>(), emptyList(), emptyArray(), emptyList(), emptyMap(), emptyMap(), emptyList())
}

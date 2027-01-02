package content.social

import WorldTest
import com.sun.net.httpserver.HttpServer
import content.bot.Bot
import content.social.clan.clan
import content.social.clan.ownClan
import content.social.report.PERMANENT
import content.social.report.epochSeconds
import content.social.report.isMuted
import io.mockk.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.InterfaceDefinition
import world.gregs.voidps.engine.client.PlayerAccountLoader
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.AccountStorage
import world.gregs.voidps.engine.data.LobbyStorage
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.rename
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.get
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.client.instruction.*
import world.gregs.voidps.network.login.protocol.encode.*
import world.gregs.voidps.network.login.registration.RegistrationResponse
import world.gregs.voidps.type.Tile
import java.io.File
import java.net.InetSocketAddress
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class LobbyTest : WorldTest() {

    private val left = mutableMapOf<Client, suspend () -> Unit>()

    @BeforeEach
    fun start() {
        for (encoder in listOf("Chat", "Clan", "Friends", "LobbyLogin", "Logout", "OpenUrl", "WorldList")) {
            mockkStatic("world.gregs.voidps.network.login.protocol.encode.${encoder}EncoderKt")
        }
    }

    @AfterEach
    fun stop() {
        unmockkAll()
        left.clear()
    }

    @Test
    fun `Friends see each other in the lobby and the world`() = runBlocking<Unit> {
        val (player, client) = createClient("player")
        player.friends["idler"] = ClanRank.Friend
        val (idler, idlerClient) = joinLobby("idler") { it.copy(friends = mapOf("player" to ClanRank.Friend)) }

        assertNull(Players.find("idler"))
        assertNotNull(Lobby.find("idler"))
        verify {
            client.sendFriendsList(match { it.single().name == "idler" && it.single().worldName == "Lobby 16" })
            idlerClient.sendFriendsList(match { it.single().name == "player" && it.single().worldName == "World 16" })
        }

        leave(idlerClient)

        assertFalse(idler in Lobby)
        verify { client.sendFriendsList(match { it.single().name == "idler" && it.single().world == 0 }) }
    }

    @Test
    fun `Private messages reach players in the lobby and the world`() = runBlocking<Unit> {
        val (player, client) = createClient("player")
        val (idler, idlerClient) = joinLobby("idler")

        idler.send(ChatPrivate("player", "hello"))
        player.send(ChatPrivate("idler", "hi"))
        tick()

        verify {
            client.privateChatFrom("idler", 0, any())
            idlerClient.privateChatFrom("player", 0, any())
        }
    }

    @Test
    fun `Everything said in the lobby goes to friends chat`() = runBlocking<Unit> {
        val owner = createPlayer(name = "owner")
        owner.ownClan?.name = "channel"
        val (first, firstClient) = joinLobby("first")
        val (second, secondClient) = joinLobby("second")
        val (_, bystander) = createClient("bystander", first.tile)
        first.send(ClanChatJoin("owner"))
        second.send(ClanChatJoin("owner"))
        tick()

        first.send(ChatTypeChange(0))
        first.send(ChatPublic("hello", 0))
        tick()

        assertEquals(2, owner.ownClan!!.members.size)
        verify(exactly = 1) {
            firstClient.clanChat("first", "channel", 0, any())
            secondClient.clanChat("first", "channel", 0, any())
        }
        verify(exactly = 0) { bystander.publicChat(any(), any(), any(), any()) }

        leave(firstClient)

        assertEquals(listOf(second), owner.ownClan!!.members.toList())
        verify { secondClient.appendClanChat(match { it.displayName == "first" && it.rank == ClanRank.Anyone.value && it.worldName == "Lobby 16" }) }
    }

    @Test
    fun `Last friends chat isn't rejoined in the lobby`() = runBlocking<Unit> {
        val owner = createPlayer(name = "owner")
        owner.ownClan?.name = "channel"

        val (idler, _) = joinLobby("idler") { it.copy(variables = it.variables + ("clan_chat" to "owner")) }

        assertNull(idler.clan)
        assertEquals("owner", idler["clan_chat", ""])
    }

    @Test
    fun `World instructions are ignored in the lobby`() = runBlocking<Unit> {
        val (idler, client) = joinLobby("idler") { it.copy(tile = Tile(3200, 3200)) }

        idler.send(Walk(3201, 3200))
        idler.send(QuickChatPrivate("idler", 1, byteArrayOf()))
        idler.send(ClanChatRank("player", 1))
        tick(3)

        assertEquals(Tile(3200, 3200), idler.tile)
        verify(exactly = 0) { client.message(any(), ChatType.ClanChat.id) }
    }

    @Test
    fun `Lobby changes don't undo changes made to the account elsewhere`() = runBlocking<Unit> {
        createPlayer(name = "player")
        val (idler, _) = joinLobby("idler")
        get<AccountStorage>().edit("idler", online = {}) { it.copy(password = "reset", variables = it.variables + ("banned_until" to 5)) }

        idler.send(FriendAdd("player"))
        idler.send(LobbyOnlineStatus(public = 2, private = 1, trade = 2))
        tick()
        get<LobbyStorage>().await("idler")

        val save = get<Storage>().load("idler")!!
        assertEquals("reset", save.password)
        assertEquals(5, save.variables["banned_until"])
        assertEquals(mapOf("player" to ClanRank.Friend), save.friends)
        assertEquals("off", save.variables["public_status"])
        assertEquals("friends", save.variables["private_status"])
        assertEquals("off", save.variables["trade_status"])
    }

    @Test
    fun `Muted from the lobby`() = runBlocking<Unit> {
        val moderator = createPlayer(name = "moderator")
        moderator.rights = PlayerRights.Mod
        val (_, client) = createClient("player")
        val (idler, idlerClient) = joinLobby("idler")

        Commands.call(moderator, "mute idler 5")
        idler.send(ChatPrivate("player", "hello"))
        tick()

        assertTrue(idler.isMuted)
        verify(exactly = 0) { client.privateChatFrom(any(), any(), any()) }
        val variables = get<Storage>().load("idler")!!.variables
        assertTrue(variables["muted_until"] as Int > epochSeconds())
        assertEquals(1, (variables["black_marks"] as List<*>).size)

        Commands.call(moderator, "unmute idler")
        assertFalse(idler.isMuted)
        leave(idlerClient)
        assertNull(get<Storage>().load("idler")!!.variables["muted_until"])
    }

    @Test
    fun `Reported from the lobby by a moderator`() = runBlocking<Unit> {
        val moderator = createPlayer(name = "moderator")
        moderator.rights = PlayerRights.Mod
        val (idler, _) = joinLobby("idler")

        moderator.send(ReportAbuse("idler", 16, 1, ""))
        tick()

        withTimeout(5_000) {
            while (get<Storage>().load("idler")!!.variables["muted_until"] == null) {
                delay(10)
            }
        }
        assertTrue(idler.isMuted)
    }

    @Test
    fun `Banned from the lobby`() = runBlocking<Unit> {
        val moderator = createPlayer(name = "moderator")
        moderator.rights = PlayerRights.Mod
        val (_, client) = joinLobby("idler")

        Commands.call(moderator, "ban idler 5")
        leave(client)
        get<LobbyStorage>().await("idler")

        coVerify { client.disconnect() }
        assertTrue(get<Storage>().load("idler")!!.variables["banned_until"] as Int > epochSeconds())
    }

    @Test
    fun `Permanent mutes need enough black marks`() = runBlocking<Unit> {
        val moderator = createPlayer(name = "moderator")
        moderator.rights = PlayerRights.Mod
        val (idler, _) = joinLobby("idler")

        Commands.call(moderator, "perm_mute idler")
        assertFalse(idler.isMuted)

        get<AccountStorage>().edit("idler", online = { it["black_marks"] = List(10) { "7:$PERMANENT" } }) { it.copy(variables = it.variables + ("black_marks" to List(10) { "7:$PERMANENT" })) }
        Commands.call(moderator, "perm_mute idler")
        assertTrue(idler.isMuted)
        assertEquals(PERMANENT, get<Storage>().load("idler")!!.variables["muted_until"])
    }

    @Test
    fun `Renamed in the lobby`() = runBlocking<Unit> {
        val (player, client) = createClient("player")
        player.friends["idler"] = ClanRank.Friend
        val (idler, _) = joinLobby("idler")

        idler.rename("sleeper")

        assertEquals(idler, Lobby.find("sleeper"))
        verify { client.sendFriendsList(match { it.single().name == "sleeper" && it.single().renamed && it.single().worldName == "Lobby 16" }) }
        get<AccountDefinitions>().remove("idler")
    }

    @Test
    fun `Kicked from friends chat in the lobby`() = runBlocking<Unit> {
        val owner = createPlayer(name = "owner")
        owner.ownClan?.name = "channel"
        val (idler, client) = joinLobby("idler") { it.copy(variables = it.variables + ("loot_share" to true)) }
        owner.send(ClanChatJoin("owner"))
        idler.send(ClanChatJoin("owner"))
        tick()
        get<LobbyStorage>().await("idler")
        val joined = get<Storage>().load("idler")!!
        assertEquals("owner", joined.variables["clan_chat"])
        assertNull(joined.variables["loot_share"])

        owner.send(ClanChatKick("idler"))
        tick()
        assertNull(idler.clan)
        leave(client)
        get<LobbyStorage>().await("idler")

        assertNull(get<Storage>().load("idler")!!.variables["clan_chat"])
    }

    @Test
    fun `Lobby logs out after an hour`() = runBlocking<Unit> {
        val (idler, client) = joinLobby("idler")
        tick()
        coVerify(exactly = 0) { client.disconnect() }

        idler.start("lobby_timeout", 1)
        tick(2)

        verify { client.logout(false) }
        coVerify { client.disconnect() }
    }

    @Test
    fun `World list only counts real players`() = runBlocking<Unit> {
        createPlayer(name = "player")
        createPlayer(name = "robot") { it["bot"] = Bot(it) }
        val (idler, client) = joinLobby("idler")

        idler.send(LobbyWorldListRefresh(42))
        tick()

        verify { client.sendWorldList(match { it.single().players == 1 }, 42) }
    }

    @Test
    fun `Quick chat reaches players in the lobby`() = runBlocking<Unit> {
        val (player, _) = createClient("player")
        player.ownClan?.name = "channel"
        val (idler, client) = joinLobby("idler")
        player.send(ClanChatJoin("player"))
        idler.send(ClanChatJoin("player"))
        tick()

        player.send(QuickChatPrivate("idler", 1, byteArrayOf()))
        player.send(QuickChatPublic(1, 1, byteArrayOf()))
        tick()

        verify {
            client.privateQuickChatFrom("player", 0, 1, any())
            client.clanQuickChat("player", "channel", 0, 1, any())
        }
    }

    @Test
    fun `Links open pages of the website`() = runBlocking<Unit> {
        val (idler, client) = joinLobby("idler")
        idler.send(OpenPage("ticketing", "inbox.ws"))
        tick()
        verify(exactly = 0) { client.openUrl(any()) }

        settings["web.site.url"] = "https://example.com"
        idler.send(OpenPage("ticketing", "inbox.ws"))
        tick()

        verify { client.openUrl("https://example.com/m=ticketing/inbox.ws") }
    }

    @Test
    fun `Details from the website are shown in the lobby`() = runBlocking<Unit> {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/lobby") { exchange ->
            val body = """{"email":"pending","recoveryDate":"2002-03-01","unreadMessages":4,"message":"Welcome"}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        settings["web.site.url"] = "http://127.0.0.1:${server.address.port}"
        settings["world.lobby.message"] = "Website is down"
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.ScriptEncoderKt")
        try {
            val (_, client) = joinLobby("idler")
            tick()
            verify {
                client.loginLobby("idler", 0, true, EmailStatus.Pending, 2, 4, any(), any(), any(), any(), any())
                client.sendScript(68, listOf(InterfaceDefinition.pack(908, 19), "Welcome"))
            }
        } finally {
            server.stop(0)
        }

        val (_, client) = joinLobby("sleeper")
        tick(10)
        verify {
            client.loginLobby("sleeper", 0, true, EmailStatus.Unregistered, 0, 0, any(), any(), any(), any(), any())
            client.sendScript(68, listOf(InterfaceDefinition.pack(908, 19), "Website is down"))
        }
    }

    @Test
    fun `Players in the lobby are told about updates`() = runBlocking<Unit> {
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
        val admin = createPlayer(name = "admin")
        admin.rights = PlayerRights.Admin
        val (_, client) = joinLobby("idler")

        Commands.call(admin, "update 5m")

        verify { client.systemUpdate(500, lobby = true) }
        World.clearQueue("system_shutdown")
        World.clearQueue("system_update")
    }

    private suspend fun joinLobby(name: String, setup: (PlayerSave) -> PlayerSave = { it }): Pair<Player, Client> {
        val loader: PlayerAccountLoader = get()
        // Accounts outlive the test which made them
        get<AccountDefinitions>().remove(name)
        File(settings["storage.players.path"] as String, "$name.toml").delete()
        assertEquals(RegistrationResponse.SUCCESS, loader.create(name, "hash", displayName = null, "localhost"))
        get<AccountStorage>().edit(name, online = {}, offline = setup)
        val client: Client = mockk(relaxed = true)
        every { client.onDisconnecting(any()) } answers { left[client] = firstArg() }
        assertNotNull(loader.loadLobby(client, name, "hash"))
        get<LobbyStorage>().await(name)
        return Lobby.find(name)!! to client
    }

    private suspend fun leave(client: Client) = left.getValue(client).invoke()

    private suspend fun Player.send(instruction: Instruction) = instructions.send(instruction)
}

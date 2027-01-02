package content.social

import WorldTest
import content.bot.Bot
import content.social.chat.ChatHistory
import content.social.clan.clan
import content.social.clan.ownClan
import io.mockk.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.SharedPlayer
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.RemotePlayers
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.get
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.instruction.*
import world.gregs.voidps.network.login.protocol.encode.*
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class SharedPlayersTest : WorldTest() {

    private lateinit var players: SharedPlayers

    @BeforeEach
    fun start() {
        for (encoder in listOf("Chat", "Clan", "Friends")) {
            mockkStatic("world.gregs.voidps.network.login.protocol.encode.${encoder}EncoderKt")
        }
        players = scripts.filterIsInstance<SharedPlayers>().first()
    }

    @AfterEach
    fun stop() {
        unmockkAll()
    }

    @Test
    fun `Friends on other worlds are told when a player logs in, changes status and logs out`() {
        val (_, remote) = remote("remote", friends = mapOf("player" to ClanRank.Friend))
        val (player, _) = createClient("player")
        verify { remote.sendFriendsList(match { it.single().name == "player" && it.single().world == 16 }) }

        player.instructions.trySend(FriendAdd("remote"))
        tick()
        verify { player.client!!.sendFriendsList(listOf(Friend("remote", "", world = 2, worldName = "World 2"))) }
        assertTrue(player["friends_changed", 0] > 0)

        world.gregs.voidps.engine.entity.Despawn.player(player)
        verify { remote.sendFriendsList(match { it.single().name == "player" && it.single().world == 0 }) }
    }

    @Test
    fun `Friend's private status on another world is respected`() {
        remote("offline", variables = mapOf("private_status" to "off"))
        remote("friends", variables = mapOf("private_status" to "friends"))
        remote("ignoring", ignores = listOf("player"))
        remote("lobby", lobby = true)
        val (player, client) = createClient("player")

        for (name in listOf("offline", "friends", "ignoring", "lobby")) {
            player.instructions.trySend(FriendAdd(name))
        }
        tick()

        for (name in listOf("offline", "friends", "ignoring")) {
            verify { client.sendFriendsList(match { it.single().name == name && it.single().world == 0 }) }
        }
        verify { client.sendFriendsList(match { it.single().name == "lobby" && it.single().worldName == "Lobby" }) }
    }

    @Test
    fun `Bots don't get what's meant for the player with their name`() {
        val (bot, botClient) = createClient("shared_bot_1:Bob")
        bot["bot"] = Bot(bot)
        bot["display_name"] = "Bob"
        val (player, client) = createClient("player")

        player.instructions.trySend(ChatPrivate("Bob", "hello"))
        tick()
        verify(exactly = 1) { botClient.privateChatFrom("player", 0, any()) }

        get<AccountDefinitions>().merge(mapOf("bob" to AccountDefinition("bob", "Bob", "", "")), emptyMap()) { false }
        player.instructions.trySend(ChatPrivate("Bob", "hello"))
        player.instructions.trySend(FriendAdd("Bob"))
        tick()
        verify(exactly = 1) {
            client.message("Unable to send message - player unavailable.", any(), any(), any(), any())
            client.sendFriendsList(match { it.single().name == "Bob" && it.single().world == 0 })
        }

        val (_, remote) = remote("bob", variables = mapOf("display_name" to "Bob"))
        player.instructions.trySend(ChatPrivate("Bob", "hello"))
        tick()
        verify(exactly = 1) {
            remote.privateChatFrom("player", 0, any())
            botClient.privateChatFrom("player", 0, any())
        }
    }

    @Test
    fun `What players on other worlds said here is kept as evidence until they leave`() {
        remote("remote")
        ChatHistory.add("remote", "private", "insult")
        assertTrue(ChatHistory.recent("remote").single().endsWith("private: insult"))

        players.remove("remote")
        assertTrue(ChatHistory.recent("remote").isEmpty())
    }

    @Test
    fun `Other worlds are told what their players were sent`() {
        mockkObject(Worlds.Single)
        val (owner, _) = createClient("owner")
        owner.ownClan!!.name = "channel"
        owner.instructions.trySend(ClanChatJoin("owner"))
        tick()
        remote("one", channel = "owner")
        remote("two", channel = "owner")
        createClient("local")

        owner.instructions.trySend(ChatPrivate("one", "hello"))
        owner.instructions.trySend(ChatPrivate("local", "hello"))
        owner.instructions.trySend(ChatTypeChange(1))
        owner.instructions.trySend(ChatPublic("Hi all", 0))
        tick()

        verify(exactly = 1) {
            Worlds.Single.send("said", "owner", "private", "hello", world = 2)
            Worlds.Single.send("said", "owner", "clan", "Hi all", world = 2)
        }
    }

    @Test
    fun `Private messages reach another world unless ignored`() {
        val (_, remote) = remote("remote")
        val (_, ignoring) = remote("ignoring", ignores = listOf("player"))
        val (player, client) = createClient("player")

        player.instructions.trySend(ChatPrivate("remote", "hello"))
        player.instructions.trySend(ChatPrivate("ignoring", "hello"))
        tick()

        verify(exactly = 1) {
            remote.privateChatFrom("player", 0, any())
            client.privateChatTo("remote", any())
            client.message("Unable to send message - player unavailable.", any(), any(), any(), any())
        }
        verify(exactly = 0) { ignoring.privateChatFrom(any(), any(), any()) }
    }

    @Test
    fun `Friends chat includes members on other worlds`() {
        val (owner, ownerClient) = createClient("owner")
        owner.ownClan!!.name = "channel"
        owner.instructions.trySend(ClanChatJoin("owner"))
        tick()
        val (member, memberClient) = remote("member", channel = "owner")
        assertEquals(setOf(owner, member), owner.clan!!.members.toSet())

        owner.instructions.trySend(ChatTypeChange(1))
        owner.instructions.trySend(ChatPublic("hello", 0))
        owner.instructions.trySend(ClanChatRank("member", 5))
        tick()
        verify {
            memberClient.clanChat("owner", "channel", 0, any())
            memberClient.appendClanChat(Member("member", 2, ClanRank.Captain.value, "World 2"))
            ownerClient.appendClanChat(Member("member", 2, ClanRank.Captain.value, "World 2"))
        }

        owner.instructions.trySend(ClanChatKick("member"))
        tick()
        verify { memberClient.leaveClanChat() }
        assertEquals(listOf(owner), owner.clan!!.members.toList())
    }

    @Test
    fun `Owner on another world decides who can join their channel`() {
        remote("owner", variables = mapOf("clan_name" to "channel", "clan_join_rank" to "Friend"), friends = mapOf("friend" to ClanRank.Friend))
        val (friend, _) = createClient("friend")
        val (stranger, _) = createClient("stranger")

        friend.instructions.trySend(ClanChatJoin("owner"))
        stranger.instructions.trySend(ClanChatJoin("owner"))
        tick()

        assertEquals("channel", friend.clan?.name)
        assertNull(stranger.clan)
    }

    @Test
    fun `Players of a world which crashed go offline`() {
        val (player, client) = createClient("player")
        player.ownClan!!.name = "channel"
        player.friends["remote"] = ClanRank.Friend
        player.instructions.trySend(ClanChatJoin("player"))
        tick()
        remote("remote", channel = "player")

        players.remove("remote")

        assertNull(RemotePlayers.find("remote"))
        assertEquals(listOf(player), player.clan!!.members.toList())
        verify {
            client.sendFriendsList(listOf(Friend("remote", "", world = 0)))
            client.appendClanChat(Member("remote", 2, ClanRank.Anyone.value, "World 2"))
        }
    }

    @Test
    fun `Friends here are told about players their world didn't know to tell`() {
        val (player, client) = createClient("player")
        player.friends["remote"] = ClanRank.Friend
        player.friends["hidden"] = ClanRank.Friend

        remote("remote")
        remote("hidden", variables = mapOf("private_status" to "off"))

        verify(exactly = 1) { client.sendFriendsList(any()) }
        verify { client.sendFriendsList(match { it.single().name == "remote" && it.single().world == 2 }) }
    }

    @Test
    fun `Name changed on another world is changed here`() {
        val (player, client) = createClient("player")
        player.friends["Remote"] = ClanRank.Friend
        val accounts = get<AccountDefinitions>()
        accounts.add(Player(accountName = "Remote"))
        val shared = SharedPlayer("remote", 2, false, mapOf("account_name" to "Remote", "previous_name" to "", "clan_name" to "channel"), emptyMap(), emptyList(), "")
        players.update(shared)
        assertEquals("Remote", accounts.getByAccount("remote")?.displayName)

        players.update(shared.copy(variables = shared.variables + ("display_name" to "Renamed")))

        assertEquals("Renamed", accounts.getByAccount("remote")?.displayName)
        assertTrue(accounts.taken("renamed", except = "player"))
        assertNull(accounts.get("remote"))
        assertEquals("Remote", accounts.clan("renamed")?.owner)
        verify { client.sendFriendsList(match { it.single().renamed && it.single().name == "Renamed" && it.single().previousName == "Remote" }) }

        // Until it's saved storage has the old name
        accounts.merge(mapOf("remote" to AccountDefinition("Remote", "Remote", "", "changed")), emptyMap()) { false }
        assertEquals(AccountDefinition("Remote", "Renamed", "Remote", "changed"), accounts.getByAccount("remote"))
    }

    @Test
    fun `CoinShare is kept on other worlds`() {
        remote("owner", variables = mapOf("clan_name" to "channel", "coin_share_setting" to "true"))

        assertTrue(get<AccountDefinitions>().clan("owner")!!.coinShare)
    }

    @Test
    fun `Members here stop sharing loot when the owner raises the rank`() {
        val (player, client) = createClient("player")
        val shared = SharedPlayer("owner", 2, false, mapOf("account_name" to "owner", "clan_name" to "channel", "clan_loot_rank" to "Anyone"), emptyMap(), emptyList(), "")
        get<AccountDefinitions>().add(Player(accountName = "owner"))
        players.update(shared)
        player.instructions.trySend(ClanChatJoin("owner"))
        tick()
        player["loot_share"] = true

        players.update(shared.copy(variables = shared.variables + ("private_status" to "off")))
        assertTrue(player["loot_share", false])

        players.update(shared.copy(variables = shared.variables + ("clan_loot_rank" to "Captain")))
        assertFalse(player["loot_share", false])
        verify { client.message("LootShare is no longer active.", any(), any(), any(), any()) }
    }

    private fun remote(
        name: String,
        variables: Map<String, String> = emptyMap(),
        friends: Map<String, ClanRank> = emptyMap(),
        ignores: List<String> = emptyList(),
        channel: String = "",
        lobby: Boolean = false,
    ): Pair<Player, Client> {
        get<AccountDefinitions>().add(Player(accountName = name))
        players.update(SharedPlayer(name, 2, lobby, mapOf("previous_name" to "") + variables, friends, ignores, channel))
        val player = RemotePlayers.find(name)!!
        val client: Client = mockk(relaxed = true)
        player.client = client
        return player to client
    }
}

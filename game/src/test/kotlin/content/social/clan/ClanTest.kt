package content.social.clan

import WorldTest
import interfaceOption
import io.mockk.clearAllMocks
import io.mockk.mockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import stringEntry
import world.gregs.voidps.cache.secure.Huffman
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.definition.InterfaceDefinitions
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.chat.ChatType
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.get
import world.gregs.voidps.network.client.instruction.*
import world.gregs.voidps.network.login.protocol.encode.appendClanChat
import world.gregs.voidps.network.login.protocol.encode.clanChat
import world.gregs.voidps.network.login.protocol.encode.interfaceText
import world.gregs.voidps.network.login.protocol.encode.message
import kotlin.collections.set
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

internal class ClanTest : WorldTest() {

    lateinit var huffman: Huffman

    @BeforeEach
    fun start() {
        huffman = get()
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.ChatEncoderKt")
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.ClanEncoderKt")
        mockkStatic("world.gregs.voidps.network.login.protocol.encode.InterfaceEncodersKt")
    }

    @Test
    fun `Can't join another players deactivated clan chat`() = runTest {
        createPlayer(name = "player")
        val (joiner, client) = createClient("joiner")

        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        verify {
            client.message("The channel you tried to join does not exist.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Can't join non existent clan chat`() = runTest {
        val (player, client) = createClient("player")

        player.instructions.send(ClanChatJoin("non-existent"))
        tick()

        verify {
            client.message("The channel you tried to join does not exist.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Can't join another clan without the minimum join rank`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"
        owner.ownClan?.joinRank = ClanRank.General
        val (joiner, client) = createClient("joiner")

        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        verify {
            client.message("You do not have a high enough rank to join this clan chat channel.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Create and join your own clan chat`() = runTest {
        val (player, client) = createClient("player")
        val clan = player.ownClan!!

        player.instructions.send(ClanChatJoin("player"))
        tick()

        player.instructions.send(ClanChatJoin("player"))
        tick()

        assertEquals("player", clan.name)
        assertEquals(1, clan.members.size)
        verify {
            client.message("Now talking in clan channel player", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `New players automatically join the default clan chat`() = runTest {
        Settings.load(mapOf("world.start.clanChat" to "player"))
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"

        val newbie = createPlayer(name = "newbie") { it["new_player"] = true }

        assertEquals(owner.ownClan, newbie.clan)
        assertEquals("player", newbie["clan_chat", ""])
        assertTrue(owner.ownClan!!.members.contains(newbie))
    }

    @Test
    fun `Existing players do not join the default clan chat`() = runTest {
        Settings.load(mapOf("world.start.clanChat" to "player"))
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"

        val existing = createPlayer(name = "existing")

        assertEquals(null, existing.clan)
        assertTrue(owner.ownClan!!.members.isEmpty())
    }

    @Test
    fun `Deactivate your own clan chat`() = runTest {
        val player = createPlayer(name = "player")
        val clan = player.ownClan!!
        clan.name = "clan"
        player.instructions.send(ClanChatJoin("player"))
        tick()

        player.interfaceOption("clan_chat", "settings", "Clan Setup")
        player.interfaceOption("clan_chat_setup", "name", "Disable")
        tick()

        assertEquals("", clan.name)
        assertEquals(0, clan.members.size)
    }

    @Test
    fun `Join another clan chat with correct rank`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"
        owner.ownClan?.joinRank = ClanRank.Corporeal
        owner.friends["joiner"] = ClanRank.Corporeal
        val (joiner, client) = createClient("joiner")

        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        verify {
            client.message("Now talking in clan channel clan", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Leave a clan chat`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"
        val (joiner, client) = createClient("joiner")
        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        joiner.instructions.send(ClanChatJoin(""))
        tick()

        verify {
            client.message("You have left the channel.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Change clan rank of a friend`() = runTest {
        createPlayer(name = "friend")
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"
        owner.friends["friend"] = ClanRank.Friend

        owner.instructions.send(ClanChatRank("friend", 2))
        tick()

        assertEquals(ClanRank.Corporeal, owner.friends["friend"])
    }

    @Test
    fun `Deleting a friend kicks them if their rank is below minimum required`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan?.name = "clan"
        owner.ownClan?.joinRank = ClanRank.Corporeal
        owner.friends["joiner"] = ClanRank.Corporeal
        val (joiner, client) = createClient("joiner")
        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        owner.instructions.send(FriendDelete("joiner"))
        tick()

        verify {
            client.message("You have been kicked from the channel.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Kick a player from a clan chat`() = runTest {
        val owner = createPlayer(name = "player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        owner.friends["joiner"] = ClanRank.Friend
        val (joiner, client) = createClient("joiner")
        owner.instructions.send(ClanChatJoin("player"))
        joiner.instructions.send(ClanChatJoin("player"))
        tick()

        owner.instructions.send(ClanChatKick("joiner"))
        tick()

        assertFalse(clan.members.contains(joiner))
        verify {
            client.message("You have been kicked from the channel.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Admins can't be kicked`() = runTest {
        val (owner, client) = createClient("player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        val admin = createPlayer(name = "admin")
        admin.rights = PlayerRights.Admin
        admin.instructions.send(ClanChatJoin("player"))
        tick()

        owner.instructions.send(ClanChatKick("admin"))
        tick()

        assertTrue(clan.members.contains(admin))
        verify {
            client.message("You are not allowed to kick in this clan chat channel.", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Changing settings in another players channel only affects your own`() = runTest {
        val clan = createPlayer(name = "player").ownClan!!
        clan.name = "clan"
        val settings = clan.copy(members = mutableListOf())
        val (member, client) = createClient("member")
        val ownClan = member.ownClan!!
        ownClan.name = "own"
        member.instructions.send(ClanChatJoin("player"))
        tick()

        member.interfaceOption("clan_chat", "settings", "Clan Setup")
        member.interfaceOption("clan_chat_setup", "enter", "General+")
        member.interfaceOption("clan_chat_setup", "talk", "Sergeant+")
        member.interfaceOption("clan_chat_setup", "kick", "Captain+")
        member.interfaceOption("clan_chat_setup", "loot", "Recruit+")
        member.interfaceOption("clan_chat_setup", "coin_share", optionIndex = 0)
        member.interfaceOption("clan_chat_setup", "name", "Set prefix")
        member.stringEntry("renamed")
        tick(50)

        assertEquals(settings, clan.copy(members = mutableListOf()))
        assertEquals(clan, member.clan)
        assertEquals("renamed", ownClan.name)
        assertEquals(ClanRank.General, ownClan.joinRank)
        assertEquals(ClanRank.Sergeant, ownClan.talkRank)
        assertEquals(ClanRank.Captain, ownClan.kickRank)
        assertEquals(ClanRank.Recruit, ownClan.lootRank)
        assertTrue(ownClan.coinShare)
        val name = InterfaceDefinitions.getComponent("clan_chat_setup", "name")!!.id
        verify {
            client.interfaceText(name, "own")
        }
    }

    @Test
    fun `Disabling your channel while in another players only disables your own`() = runTest {
        val owner = createPlayer(name = "player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        val member = createPlayer(name = "member")
        val ownClan = member.ownClan!!
        ownClan.name = "own"
        val visitor = createPlayer(name = "visitor")
        owner.instructions.send(ClanChatJoin("player"))
        member.instructions.send(ClanChatJoin("player"))
        visitor.instructions.send(ClanChatJoin("member"))
        tick()

        member.interfaceOption("clan_chat", "settings", "Clan Setup")
        member.interfaceOption("clan_chat_setup", "name", "Disable")
        tick()

        assertEquals("clan", clan.name)
        assertEquals(listOf(owner, member), clan.members)
        assertEquals("", ownClan.name)
        assertTrue(ownClan.members.isEmpty())
        assertNull(visitor.clan)
    }

    @ParameterizedTest
    @ValueSource(booleans = [true, false])
    fun `Admins can change another players channel whether its owner is online or not`(online: Boolean) = runTest {
        val owner = createPlayer(name = "player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        val storage: Storage = get()
        if (!online) {
            val queue: SaveQueue = get()
            queue.save(owner)
            queue.run()
            queue.awaitInFlight()
            Players.remove(owner)
        }
        val (admin, client) = createClient("admin")
        admin.rights = PlayerRights.Admin
        val ownClan = admin.ownClan!!
        ownClan.name = "own"
        val settings = ownClan.copy(members = mutableListOf())
        admin.instructions.send(ClanChatJoin("player"))
        tick()

        admin.interfaceOption("clan_chat", "settings", "Clan Setup")
        admin.interfaceOption("clan_chat_setup", "enter", "Recruit+")
        admin.interfaceOption("clan_chat_setup", "talk", "Sergeant+")
        admin.interfaceOption("clan_chat_setup", "kick", "Captain+")
        admin.interfaceOption("clan_chat_setup", "loot", "General+")
        admin.interfaceOption("clan_chat_setup", "coin_share", optionIndex = 0)
        admin.interfaceOption("clan_chat_setup", "name", "Set prefix")
        admin.stringEntry("renamed")
        tick(50)

        assertEquals("renamed", clan.name)
        assertEquals(ClanRank.Recruit, clan.joinRank)
        assertEquals(ClanRank.Sergeant, clan.talkRank)
        assertEquals(ClanRank.Captain, clan.kickRank)
        assertEquals(ClanRank.General, clan.lootRank)
        assertTrue(clan.coinShare)
        val expected = mapOf(
            "clan_name" to "renamed",
            "clan_join_rank" to "Recruit",
            "clan_talk_rank" to "Sergeant",
            "clan_kick_rank" to "Captain",
            "clan_loot_rank" to "General",
            "coin_share_setting" to true,
        )
        fun saved(): Map<String, Any?> = expected.keys.associateWith { if (online) owner.get<Any>(it) else storage.load("player")!!.variables[it] }
        // Offline owners are saved in the background, on Windows reading the file as it's replaced fails
        tickIf { (runCatching { saved() }.getOrNull() != expected).also { if (it) Thread.sleep(10) } }
        assertEquals(expected, saved())
        assertEquals(settings, ownClan.copy(members = mutableListOf()))
        assertTrue(expected.keys.none { admin.contains(it) })
        val name = InterfaceDefinitions.getComponent("clan_chat_setup", "name")!!.id
        verify {
            client.interfaceText(name, "clan")
        }
    }

    @Test
    fun `Settings of an owner who was just saved for the last time are saved with their account`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan!!.name = "clan"
        owner["logout_saved"] = true
        val admin = createPlayer(name = "admin")
        admin.rights = PlayerRights.Admin
        admin.instructions.send(ClanChatJoin("player"))
        tick()

        admin.interfaceOption("clan_chat", "settings", "Clan Setup")
        admin.interfaceOption("clan_chat_setup", "talk", "Sergeant+")

        assertEquals(ClanRank.Sergeant, owner.ownClan!!.talkRank)
        assertFalse(owner.contains("clan_talk_rank"))
    }

    @Test
    fun `Turning coin share on and off again in an offline players channel leaves it off`() = runTest {
        val owner = createPlayer(name = "player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        Players.remove(owner)
        val admin = createPlayer(name = "admin")
        admin.rights = PlayerRights.Admin
        admin.instructions.send(ClanChatJoin("player"))
        tick()

        admin.interfaceOption("clan_chat", "settings", "Clan Setup")
        repeat(2) {
            admin.interfaceOption("clan_chat_setup", "coin_share", optionIndex = 0)
        }
        tick(50)

        assertFalse(clan.coinShare)
    }

    @Test
    fun `Admins can change their own channel when they aren't in another`() = runTest {
        val admin = createPlayer(name = "admin")
        admin.rights = PlayerRights.Admin
        val ownClan = admin.ownClan!!
        ownClan.name = "own"

        admin.interfaceOption("clan_chat", "settings", "Clan Setup")
        admin.interfaceOption("clan_chat_setup", "talk", "Sergeant+")

        assertEquals(ClanRank.Sergeant, ownClan.talkRank)
        assertEquals("Sergeant", admin["clan_talk_rank", ""])
    }

    @ParameterizedTest
    @EnumSource(PlayerRights::class, names = ["None", "Admin"])
    fun `Friend changes in another players channel only affect your own`(rights: PlayerRights) = runTest {
        val (owner, client) = createClient("player")
        owner.ownClan!!.name = "clan"
        val member = createPlayer(name = "member")
        member.rights = rights
        member.ownClan!!.name = "own"
        val visitor = createPlayer(name = "visitor")
        for (player in listOf(owner, member, visitor)) {
            player.instructions.send(ClanChatJoin("player"))
        }
        tick()
        clearAllMocks(answers = false)

        member.instructions.send(FriendAdd("visitor"))
        member.instructions.send(ClanChatRank("visitor", 2))
        tick()
        assertEquals(ClanRank.Corporeal, member.friends["visitor"])
        member.instructions.send(FriendDelete("visitor"))
        tick()

        verify(exactly = 0) {
            client.appendClanChat(any())
        }
    }

    @Test
    fun `Deleting a friend from another players channel removes them from your own`() = runTest {
        createPlayer(name = "player").ownClan!!.name = "clan"
        val owner = createPlayer(name = "owner")
        owner.ownClan!!.name = "own"
        owner.ownClan!!.joinRank = ClanRank.Friend
        owner.friends["friend"] = ClanRank.Friend
        val friend = createPlayer(name = "friend")
        owner.instructions.send(ClanChatJoin("player"))
        friend.instructions.send(ClanChatJoin("owner"))
        tick()
        assertEquals(owner.ownClan, friend.clan)

        owner.instructions.send(FriendDelete("friend"))
        tick()

        assertNull(friend.clan)
    }

    @Test
    fun `Raising the join rank kicks everyone below it`() = runTest {
        val owner = createPlayer(name = "player")
        val clan = owner.ownClan!!
        clan.name = "clan"
        val members = List(3) { createPlayer(name = "member$it") }
        for (player in members + owner) {
            player.instructions.send(ClanChatJoin("player"))
        }
        tick()
        assertEquals(4, clan.members.size)

        owner.interfaceOption("clan_chat", "settings", "Clan Setup")
        owner.interfaceOption("clan_chat_setup", "enter", "Any friends")

        assertEquals(listOf(owner), clan.members)
    }

    @Test
    fun `Raising the loot rank stops members below it sharing loot`() = runTest {
        val owner = createPlayer(name = "player")
        owner.ownClan!!.name = "clan"
        owner["loot_share"] = true
        val member = createPlayer(name = "member")
        member["loot_share"] = true
        member.instructions.send(ClanChatJoin("player"))
        tick()

        owner.interfaceOption("clan_chat", "settings", "Clan Setup")
        owner.interfaceOption("clan_chat_setup", "loot", "General+")
        tick(50)

        assertTrue(owner["loot_share", false])
        assertFalse(member["loot_share", false])
    }

    @Test
    fun `Joining too many channels in a minute blocks joining`() = runTest {
        val (player, client) = createClient("player")

        repeat(13) {
            player.instructions.send(ClanChatJoin("non-existent"))
            tick()
        }

        verify {
            client.message("You are temporarily blocked from joining channels - please try again later!", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Channel join attempts are forgotten after a minute`() = runTest {
        val (player, client) = createClient("player")

        repeat(3) {
            repeat(6) {
                player.instructions.send(ClanChatJoin("non-existent"))
                tick()
            }
            tick(100)
        }

        verify(exactly = 0) {
            client.message("You are temporarily blocked from joining channels - please try again later!", ChatType.ClanChat.id)
        }
    }

    @Test
    fun `Talk in clan chat`() = runTest {
        val owner = createPlayer(name = "owner")
        val clan = owner.ownClan!!
        clan.name = "clan"
        clan.talkRank = ClanRank.Corporeal
        val (player, client) = createClient("player")
        owner.friends["player"] = ClanRank.Corporeal
        player.instructions.send(ClanChatJoin("owner"))

        player.instructions.send(ChatTypeChange(1))
        player.instructions.send(ChatPublic("Hi", 0))
        tick()

        verify {
            client.clanChat("player", "clan", 0, byteArrayOf(2, 13, -56))
        }
    }

    @Test
    fun `Can't talk without the minimum rank`() = runTest {
        val owner = createPlayer(name = "owner")
        val clan = owner.ownClan!!
        val (player, client) = createClient("player")
        clan.name = "clan"
        clan.talkRank = ClanRank.General
        player.instructions.send(ClanChatJoin("owner"))

        player.instructions.send(ChatTypeChange(1))
        player.instructions.send(ChatPublic("Hi", 0))
        tick()

        verify {
            client.message("You are not allowed to talk in this clan chat.", ChatType.ClanChat.id)
        }
    }
}

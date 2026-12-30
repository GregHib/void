package world.gregs.voidps.engine.data.definition

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank

class AccountDefinitionsTest {

    private lateinit var definitions: AccountDefinitions

    @BeforeEach
    fun setUp() {
        definitions = AccountDefinitions()
    }

    @Test
    fun `Names are taken by display names and account names of other accounts`() {
        definitions.merge(mapOf("alice" to definition("alice", "Bobby", hash = "hash")), emptyMap()) { false }

        assertTrue(definitions.taken("bobby"))
        assertTrue(definitions.taken("ALICE"))
        assertTrue(definitions.taken("alice", except = "carol"))
        assertFalse(definitions.taken("alice", except = "Alice"))
        assertFalse(definitions.taken("Bobby", except = "alice"))
        assertFalse(definitions.taken("carol"))
    }

    @Test
    fun `Name is taken when another account has it even if the checker's display name matches`() {
        // Saves from before names were checked against account names can collide
        definitions.merge(
            mapOf(
                "alice" to definition("alice", "Bob", hash = "hash"),
                "bob" to definition("bob", "Robert", hash = "hash"),
            ),
            emptyMap(),
        ) { false }

        assertTrue(definitions.taken("bob", except = "alice"))
        assertTrue(definitions.taken("bob", except = "bob"))
        assertFalse(definitions.taken("robert", except = "bob"))
    }

    @Test
    fun `Remove drops definition display name and clan`() {
        definitions.merge(mapOf("account" to definition("account", "Name", hash = "hash")), mapOf("name" to Clan(owner = "account", ownerDisplayName = "Name", friends = emptyMap(), ignores = emptyList()))) { false }

        definitions.remove("Account")

        assertNull(definitions.get("Name"))
        assertNull(definitions.getByAccount("account"))
        assertNull(definitions.displayNames["account"])
        assertNull(definitions.clan("Name"))
    }

    @Test
    fun `Remove leaves an account which has been given the same name`() {
        definitions.merge(mapOf("one" to definition("one", "Max", hash = "one_hash")), mapOf("one" to clan("one", "Max"))) { false }
        definitions.merge(mapOf("two" to definition("two", "Max", hash = "two_hash")), mapOf("two" to clan("two", "Max"))) { false }

        definitions.remove("one")

        assertEquals("two", definitions.get("Max")?.accountName)
        assertEquals("two_hash", definitions.getByAccount("two")?.passwordHash)
        assertEquals("two", definitions.clan("Max")?.owner)
        assertNull(definitions.getByAccount("one"))
    }

    @Test
    fun `Remove unknown account is ignored`() {
        definitions.remove("missing")

        assertNull(definitions.getByAccount("missing"))
    }

    @Test
    fun `Account given another's old display name isn't mistaken for it`() {
        definitions.merge(mapOf("one" to definition("one", "Bob", hash = "one_hash")), emptyMap()) { false }

        // First changed theirs on another world
        definitions.merge(mapOf("two" to definition("two", "Bob", hash = "two_hash")), emptyMap()) { false }

        assertEquals("two", definitions.getByAccount("two")?.accountName)
        assertEquals("two_hash", definitions.getByAccount("two")?.passwordHash)
        assertEquals("one", definitions.getByAccount("one")?.accountName)
        assertEquals("two", definitions.get("Bob")?.accountName)

        definitions.merge(mapOf("one" to definition("one", "Joe", hash = "one_hash")), emptyMap()) { false }

        assertEquals("one", definitions.get("Joe")?.accountName)
        assertEquals("one_hash", definitions.getByAccount("one")?.passwordHash)
        assertEquals("two", definitions.get("Bob")?.accountName)
    }

    @Test
    fun `Accounts with another's name as display name are both loaded`() {
        for (reversed in listOf(false, true)) {
            val accounts = listOf(definition("bob", "bob", hash = "bob_hash"), definition("alice", "Bob", hash = "alice_hash"))
            val names = if (reversed) accounts.reversed() else accounts
            val storage: Storage = mockk(relaxed = true)
            every { storage.names() } returns names.associateByTo(linkedMapOf()) { it.accountName }
            every { storage.clans() } returns names.associateTo(linkedMapOf()) { it.accountName to clan(it.accountName, it.displayName) }
            definitions = AccountDefinitions().load(storage)
            definitions.merge(storage.names(), storage.clans()) { false }

            assertEquals("bob_hash", definitions.getByAccount("bob")?.passwordHash)
            assertEquals("alice_hash", definitions.getByAccount("alice")?.passwordHash)
            assertEquals("bob", definitions.get("Bob")?.accountName)
            assertEquals("bob", definitions.clan("Bob")?.owner)
            assertNull(definitions.clanByAccount("alice"))
            assertNull(definitions.namesake(Player(accountName = "bob")))
            assertEquals("bob", definitions.namesake(Player(accountName = "alice", variables = mutableMapOf("display_name" to "Bob")))?.accountName)

            definitions.update("alice", "Alice", "Bob")

            assertEquals("alice", definitions.get("Alice")?.accountName)
            assertEquals("bob", definitions.get("Bob")?.accountName)
            assertEquals("bob", definitions.clan("Bob")?.owner)
        }
    }

    @Test
    fun `Bots don't hide players with the same name`() {
        val storage: Storage = mockk(relaxed = true)
        every { storage.names() } returns linkedMapOf("bob" to definition("Bob", "Bob", hash = "hash"), "shared_bot_2:bob" to definition("shared_bot_2:Bob", "Bob", hash = ""))
        every { storage.clans() } returns linkedMapOf("bob" to clan("Bob", "Bob"), "shared_bot_2:bob" to clan("shared_bot_2:Bob", "Bob"))

        definitions.load(storage)
        definitions.merge(storage.names(), storage.clans()) { false }

        assertEquals("Bob", definitions.getByAccount("bob")?.accountName)
        assertEquals("Bob", definitions.clan("bob")?.owner)
    }

    @Test
    fun `Merge adds new definitions and display names`() {
        val definition = definition("new_account", "Newbie", hash = "hash")

        val count = definitions.merge(mapOf("new_account" to definition), emptyMap()) { false }

        assertEquals(1, count)
        assertSame(definition, definitions.get("Newbie"))
        assertEquals("Newbie", definitions.displayNames["new_account"])
    }

    @Test
    fun `Merge updates existing definition in place`() {
        val existing = definition("account", "Old name", hash = "old_hash")
        definitions.merge(mapOf("account" to existing), emptyMap()) { false }

        val count = definitions.merge(mapOf("account" to definition("account", "New name", hash = "new_hash")), emptyMap()) { false }

        assertEquals(1, count)
        val updated = definitions.get("New name")
        assertSame(existing, updated)
        assertEquals("New name", updated?.displayName)
        assertEquals("new_hash", updated?.passwordHash)
        assertEquals("New name", definitions.displayNames["account"])
    }

    @Test
    fun `Merge skips unchanged definitions`() {
        definitions.merge(mapOf("account" to definition("account", "Name", hash = "hash")), emptyMap()) { false }

        val count = definitions.merge(mapOf("account" to definition("account", "Name", hash = "hash")), emptyMap()) { false }

        assertEquals(0, count)
    }

    @Test
    fun `Merge skips accounts matching predicate`() {
        val existing = definition("online_account", "Online", hash = "memory_hash")
        definitions.merge(mapOf("online_account" to existing), emptyMap()) { false }

        val count = definitions.merge(mapOf("online_account" to definition("online_account", "Online", hash = "storage_hash")), emptyMap()) { account ->
            account == "online_account"
        }

        assertEquals(0, count)
        assertEquals("memory_hash", definitions.get("Online")?.passwordHash)
    }

    @Test
    fun `Merge never removes definitions absent from storage`() {
        definitions.merge(mapOf("account" to definition("account", "Name", hash = "hash")), emptyMap()) { false }

        definitions.merge(emptyMap(), emptyMap()) { false }

        assertEquals("hash", definitions.get("Name")?.passwordHash)
    }

    @Test
    fun `Merge adds new clans`() {
        val clan = clan("owner_account", "Owner")

        definitions.merge(emptyMap(), mapOf("owner_account" to clan)) { false }

        assertSame(clan, definitions.clan("Owner"))
    }

    @Test
    fun `Clans are found by display name after loading`() {
        val clan = clan("owner_account", "Owner")
        val storage = mockk<Storage>()
        every { storage.names() } returns mapOf("owner_account" to definition("owner_account", "Owner", hash = "hash"))
        every { storage.clans() } returns mapOf("owner_account" to clan)

        definitions.load(storage)

        assertSame(clan, definitions.clan("Owner"))
        assertNull(definitions.clan("owner_account"))
    }

    @Test
    fun `Merge moves the clan of a renamed account`() {
        val clan = clan("owner_account", "Owner")
        definitions.merge(mapOf("owner_account" to definition("owner_account", "Owner", hash = "hash")), mapOf("owner_account" to clan)) { false }

        definitions.merge(mapOf("owner_account" to definition("owner_account", "Renamed", hash = "hash")), mapOf("owner_account" to clan("owner_account", "Renamed"))) { false }

        assertSame(clan, definitions.clan("Renamed"))
        assertEquals("Renamed", clan.ownerDisplayName)
        assertNull(definitions.clan("Owner"))
    }

    @Test
    fun `Merge updates existing clan in place preserving members`() {
        val existing = clan("owner_account", "Owner")
        val member = Player(accountName = "member_account")
        existing.members.add(member)
        definitions.merge(emptyMap(), mapOf("owner_account" to existing)) { false }

        val update = clan("owner_account", "Owner", name = "New clan", joinRank = ClanRank.Friend, friends = mapOf("friend" to ClanRank.Recruit))
        definitions.merge(emptyMap(), mapOf("owner_account" to update)) { false }

        val merged = definitions.clan("Owner")
        assertSame(existing, merged)
        assertEquals("New clan", merged?.name)
        assertEquals(ClanRank.Friend, merged?.joinRank)
        assertEquals(mapOf("friend" to ClanRank.Recruit), merged?.friends)
        assertEquals(listOf(member), merged?.members)
    }

    @Test
    fun `Merge skips clans whose owner matches predicate`() {
        val clan = clan("online_account", "Online")

        definitions.merge(emptyMap(), mapOf("online_account" to clan)) { account ->
            account == "online_account"
        }

        assertNull(definitions.clan("Online"))
    }

    private fun definition(account: String, display: String, hash: String) = AccountDefinition(
        accountName = account,
        displayName = display,
        previousName = "",
        passwordHash = hash,
    )

    private fun clan(
        owner: String,
        display: String,
        name: String = "",
        joinRank: ClanRank = ClanRank.Anyone,
        friends: Map<String, ClanRank> = emptyMap(),
    ) = Clan(
        owner = owner,
        ownerDisplayName = display,
        name = name,
        friends = friends,
        ignores = emptyList(),
        joinRank = joinRank,
    )
}

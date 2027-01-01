package world.gregs.voidps.storage

import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.RecentEvent
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.exchange.Claim
import world.gregs.voidps.engine.data.exchange.ExchangeHistory
import world.gregs.voidps.engine.data.exchange.ExchangeOffer
import world.gregs.voidps.engine.data.exchange.OfferState
import world.gregs.voidps.engine.data.exchange.OpenOffers
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.type.Tile
import kotlin.test.*

abstract class StorageTest {

    abstract val storage: Storage

    @Test
    fun `Store an account`() {
        storage.save(listOf(save))

        val account = storage.load(save.name)

        assertNotNull(account)
        assertEquals(save.name, account.name)
        assertEquals(save.password, account.password)
        assertEquals(save.tile, account.tile)
        assertContentEquals(save.experience, account.experience)
        assertContentEquals(save.blocked, account.blocked)
        assertContentEquals(save.levels, account.levels)
        assertEquals(save.male, account.male)
        assertContentEquals(save.looks, account.looks)
        assertContentEquals(save.colours, account.colours)
        assertEquals(save.variables.keys, account.variables.keys)
        for ((key, value) in save.variables) {
            assertEquals(value, account.variables[key])
        }
        assertEquals(save.inventories.keys, account.inventories.keys)
        for ((key, value) in save.inventories) {
            assertContentEquals(value, account.inventories[key])
        }
        assertEquals(save.friends.keys, account.friends.keys)
        for ((friend, rank) in save.friends) {
            assertEquals(rank, account.friends[friend])
        }
        assertContentEquals(save.ignores, account.ignores)
        assertEquals(save.kills, account.kills)
        assertEquals(save.records, account.records)
    }

    @Test
    fun `Create a new account`() {
        assertTrue(storage.create(save))

        val account = storage.load(save.name)

        assertNotNull(account)
        assertEquals(save.name, account.name)
        assertEquals(save.password, account.password)
        assertEquals(save.variables.keys, account.variables.keys)
        assertTrue(storage.exists(save.name))
    }

    @Test
    fun `Create an existing account fails without overriding`() {
        storage.save(listOf(save))

        val duplicate = save.copy(password = "different")
        assertFalse(storage.create(duplicate))

        val account = storage.load(save.name)
        assertNotNull(account)
        assertEquals(save.password, account.password)
    }

    @Test
    fun `Create an email named account`() {
        val email = save.copy(name = "Someone@Example.com")
        assertTrue(storage.create(email))

        assertTrue(storage.exists("someone@example.com"))
        val account = storage.load("someone@example.com")
        assertNotNull(account)
        assertEquals("Someone@Example.com", account.name)
    }

    @Test
    fun `Store an existing account overrides data`() {
        storage.save(listOf(save))

        val override = save.copy(
            tile = Tile(1234, 5432, 1),
            experience = save.experience.clone().apply { this[0] = 100 },
            levels = save.levels.clone().apply { this[0] = 10 },
            blocked = save.blocked.toMutableList().apply {
                add(Skill.Attack)
                remove(Skill.Prayer)
            },
            male = false,
            variables = save.variables.toMutableMap().apply { remove("in_wilderness") },
            inventories = save.inventories.toMutableMap().apply { remove("bank") },
            friends = save.friends.toMutableMap().apply {
                put("Bob", ClanRank.Captain)
                remove("Greg")
            },
            offers = Array(6) { if (it == 0) ExchangeOffer(2, "whip", 1, 2, OfferState.OpenBuy) else ExchangeOffer() },
            history = listOf(ExchangeHistory("item", 123, 321)),
            kills = mapOf("chickens" to 4, "kree_arra" to 2),
            records = mapOf("kree_arra" to 1234, "kree_arra_duo" to 4321),
        )
        storage.save(listOf(override))

        val account = storage.load(save.name)

        assertNotNull(account)
        assertEquals(override.name, account.name)
        assertEquals(override.password, account.password)
        assertEquals(override.tile, account.tile)
        assertContentEquals(override.experience, account.experience)
        assertContentEquals(override.blocked, account.blocked)
        assertContentEquals(override.levels, account.levels)
        assertEquals(override.male, account.male)
        assertContentEquals(override.looks, account.looks)
        assertContentEquals(override.colours, account.colours)
        assertEquals(override.variables.keys, account.variables.keys)
        for ((key, value) in override.variables) {
            assertEquals(value, account.variables[key])
        }
        assertFalse(account.variables.containsKey("in_wilderness"))
        assertEquals(override.inventories.keys, account.inventories.keys)
        for ((key, value) in override.inventories) {
            assertContentEquals(value, account.inventories[key])
        }
        assertFalse(account.inventories.containsKey("bank"))
        assertEquals(override.friends.keys, account.friends.keys)
        for ((friend, rank) in override.friends) {
            assertEquals(rank, account.friends[friend])
        }
        assertFalse(account.friends.containsKey("Greg"))
        assertContentEquals(override.ignores, account.ignores)
        assertContentEquals(override.offers, account.offers)
        assertEquals(override.kills, account.kills)
        assertEquals(override.records, account.records)
    }

    @Test
    fun `Loaded list variables are mutable`() {
        storage.save(
            listOf(
                save.copy(
                    variables = mapOf(
                        "skill_stat_flash" to emptyList<String>(),
                        "unlocked_music_0" to listOf("scape_summon"),
                        "favourite_numbers" to listOf(11, 42),
                    ),
                ),
            ),
        )

        val account = assertNotNull(storage.load(save.name))

        // Regression: empty string-lists used to load as a read-only EmptyList, crashing addVarbit().
        @Suppress("UNCHECKED_CAST")
        (account.variables["skill_stat_flash"] as MutableList<Any>).add("attack")
        @Suppress("UNCHECKED_CAST")
        (account.variables["unlocked_music_0"] as MutableList<Any>).add("scape_theme")
        @Suppress("UNCHECKED_CAST")
        (account.variables["favourite_numbers"] as MutableList<Any>).add(64)
    }

    @Test
    fun `Load every account`() {
        val other = save.copy(
            name = "zezima",
            experience = IntArray(25) { 100 },
            levels = IntArray(25) { 2 },
            variables = mapOf("display_name" to "Zezima", "meaning" to 7),
            inventories = mapOf("inventory" to Array(28) { Item.EMPTY }.apply { this[0] = Item("coins", 5) }),
            offers = emptyArray(),
            history = emptyList(),
            kills = mapOf("chickens" to 1),
            records = emptyMap(),
            recentEvents = listOf(RecentEvent(1, "First", "a"), RecentEvent(2, "Second", "b")),
        )
        storage.save(listOf(save, other))

        val accounts = storage.accounts().associateBy { it.name }

        assertEquals(setOf(save.name, other.name), accounts.keys)
        for (expected in listOf(save, other)) {
            val account = accounts.getValue(expected.name)
            assertContentEquals(expected.experience, account.experience)
            assertContentEquals(expected.levels, account.levels)
            assertEquals(expected.variables, account.variables)
            assertEquals(expected.inventories.keys, account.inventories.keys)
            for ((key, value) in expected.inventories) {
                assertContentEquals(value, account.inventories[key])
            }
            assertEquals(expected.offers.map { it.id }, account.offers.filter { !it.isEmpty() }.map { it.id })
            assertEquals(expected.history, account.history)
            assertEquals(expected.kills, account.kills)
            assertEquals(expected.records, account.records)
            assertEquals(expected.recentEvents, account.recentEvents)
        }
    }

    @Test
    fun `No accounts gives empty list`() {
        assertTrue(storage.accounts().isEmpty())
    }

    @Test
    fun `Loading non-existent account returns null`() {
        assertNull(storage.load(save.name))
    }

    @Test
    fun `Check if account name exists`() {
        assertFalse(storage.exists(save.name))

        storage.save(listOf(save))

        assertTrue(storage.exists(save.name))
    }

    @Test
    fun `Load clan from stored account`() {
        storage.save(
            listOf(
                save.copy(
                    variables = save.variables.toMutableMap().apply {
                        remove("display_name")
                    },
                ),
            ),
        )

        val clans = storage.clans()

        assertEquals(1, clans.size)
        val clan = clans[save.name]
        assertNotNull(clan)
        assertEquals(save.name, clan.owner)
        assertEquals(save.name, clan.ownerDisplayName)
        assertEquals(save.variables["clan_name"], clan.name)
        assertEquals(save.friends.keys, clan.friends.keys)
        for ((friend, rank) in save.friends) {
            assertEquals(rank, clan.friends[friend])
        }
        assertContentEquals(save.ignores, clan.ignores)
        assertEquals(ClanRank.Owner, clan.joinRank)
        assertEquals(ClanRank.Friend, clan.talkRank)
        assertEquals(ClanRank.Owner, clan.kickRank)
        assertEquals(ClanRank.Friend, clan.lootRank)
        assertTrue(clan.coinShare)
        assertTrue(clan.members.isEmpty())
    }

    @Test
    fun `Load clan of account without any variables`() {
        storage.save(listOf(save.copy(variables = emptyMap())))

        val clan = storage.clans()[save.name]

        assertNotNull(clan)
        assertEquals(save.name, clan.ownerDisplayName)
        assertEquals("", clan.name)
        assertEquals(save.friends, clan.friends)
    }

    @Test
    fun `Load clan default values`() {
        storage.save(listOf(save.copy(variables = mapOf("display_name" to save.name))))

        val clans = storage.clans()

        assertEquals(1, clans.size)
        val clan = clans[save.name]
        assertNotNull(clan)
        assertEquals(save.name, clan.owner)
        assertEquals(save.name, clan.ownerDisplayName)
        assertEquals("", clan.name)
        assertEquals(ClanRank.Anyone, clan.joinRank)
        assertEquals(ClanRank.Anyone, clan.talkRank)
        assertEquals(ClanRank.Corporeal, clan.kickRank)
        assertEquals(ClanRank.None, clan.lootRank)
        assertFalse(clan.coinShare)
        assertTrue(clan.members.isEmpty())
    }

    @Test
    fun `Get names from stored account`() {
        val save = save.copy(
            variables = save.variables.toMutableMap().apply {
                this["name_history"] = listOf("oldest_name", "previous_name")
            },
        )
        storage.save(listOf(save))

        val names = storage.names()

        assertEquals(1, names.size)
        val name = names[save.name.lowercase()]
        assertNotNull(name)
        assertEquals(save.name, name.accountName)
        assertEquals(save.variables["display_name"], name.displayName)
        assertEquals("previous_name", name.previousName)
    }

    @Test
    fun `Load default name values`() {
        val save = save.copy(variables = emptyMap())
        storage.save(listOf(save))

        val names = storage.names()

        assertEquals(1, names.size)
        val name = names[save.name]
        assertNotNull(name)
        assertEquals(save.name, name.accountName)
        assertEquals(save.name, name.displayName)
        assertEquals("", name.previousName)

        storage.save(listOf(save.copy(variables = mapOf("name_history" to emptyList<String>()))))
        assertEquals("", storage.names()[save.name]!!.previousName)
    }

    @Test
    fun `No accounts gives empty names`() {
        assertTrue(storage.names().isEmpty())
    }

    @Test
    fun `No accounts gives empty clans`() {
        assertTrue(storage.clans().isEmpty())
    }

    @Test
    fun `Offers stay in the slot they were made in`() {
        val offers = Array(6) { if (it == 3) ExchangeOffer(7, "whip", 1, 2, OfferState.OpenBuy) else ExchangeOffer() }
        storage.save(listOf(save.copy(offers = offers)))

        assertContentEquals(offers, storage.load(save.name)!!.offers)
        assertContentEquals(offers, storage.accounts().single().offers)
    }

    @Test
    fun `Load open offers`() {
        storage.save(listOf(save, save.copy(name = "other", offers = emptyArray())))
        val open = OpenOffers()
        for (id in 11..13) {
            val offer = ExchangeOffer(id, "whip", 5, 20, if (id == 13) OfferState.PendingBuy else OfferState.PendingSell)
            open.add(offer)
            if (offer.sell) open.sell(save.name, offer) else open.buy("other", offer)
        }
        storage.saveOffers(open)

        for (days in listOf(0, 7)) {
            val loaded = storage.offers(days)
            assertEquals(listOf(11, 12), loaded.selling("whip")[20]?.map { it.id }?.sorted())
            assertEquals(listOf("other"), loaded.buying("whip")[20]?.map { it.account })
            assertEquals(3, loaded.size)
        }
    }

    @Test
    fun `Re-saving offers with an outstanding claim doesn't fail`() {
        // The seed account holds offer id 1; persist it first.
        storage.save(listOf(save))

        // A claim can reference an existing offer while that offer's owner is offline.
        storage.saveClaims(mapOf(1 to Claim(4, 123)))

        // Re-saving the account deletes and reinserts the player's offers. This previously threw a
        // foreign-key violation because the outstanding claim still referenced offer id 1.
        storage.save(listOf(save))

        assertEquals(Claim(4, 123), storage.claims()[1])
    }

    companion object {
        val save = PlayerSave(
            name = "durial_321",
            password = "abcdefghijklmnopqrstuvwxyz0123456789",
            tile = Tile(2967, 3383, 0),
            experience = IntArray(25) { 140000000 }.apply {
                this[0] = 87715587
                this[1] = 43857765
                this[2] = 118056065
                this[3] = 87715587
                this[4] = 19860680
                this[6] = 79446142
            },
            blocked = listOf(Skill.Prayer),
            levels = IntArray(25) { 99 }.apply {
                this[0] = 95
                this[1] = 88
                this[2] = 98
                this[3] = 950
                this[4] = 80
                this[6] = 94
            },
            male = true,
            looks = intArrayOf(2, 14, 460, 592, 368, 624, 437),
            colours = intArrayOf(1, 93, 94, 4, 0),
            variables = mapOf(
                "display_name" to "Durial321",
                "in_pvp" to true,
                "in_wilderness" to true,
                "unlocked_music_0" to listOf("scape_summon", "scape_theme"),
                "unlocked_music_1" to listOf("harmony", "fanfare"),
                "xp_counter" to 309664028.75,
                "name_history" to emptyList<String>(),
                "clan_name" to "falador fun",
                "clan_talk_rank" to "Friend",
                "coin_share_setting" to true,
                "clan_loot_rank" to "Friend",
                "clan_kick_rank" to "Owner",
                "clan_join_rank" to "Owner",
                "meaning" to 42,
                "life" to 4124700000L,
                "favourite_numbers" to listOf(11, 42, 64),
            ),
            inventories = mapOf(
                "worn_equipment" to Array(14) { Item.EMPTY }.apply {
                    this[0] = Item("green_partyhat")
                    this[1] = Item("fire_cape")
                    this[2] = Item("amulet_of_fury")
                    this[3] = Item("abyssal_whip")
                    this[4] = Item("ahrims_robe_top")
                    this[5] = Item("toktz_ket_xil")
                    this[7] = Item("ahrims_robe_skirt")
                    this[9] = Item("culinaromancers_gloves_10")
                    this[10] = Item("rock_climbing_boots")
                    this[12] = Item("berserker_ring")
                },
                "inventory" to Array(28) { Item.EMPTY }.apply {
                    this[0] = Item("armadyl_godsword")
                    this[1] = Item("prayer_potion_4")
                },
                "bank" to Array(516) { Item.EMPTY }.apply {
                    this[0] = Item("coins", 420000000)
                },
            ),
            friends = mapOf("Greg" to ClanRank.Friend),
            ignores = listOf("Mod Murdoch"),
            offers = arrayOf(ExchangeOffer(1, "item", 4, 123, OfferState.PendingSell, 1, 321)),
            history = listOf(ExchangeHistory("item", 123, 321)),
            kills = mapOf("chickens" to 4, "kree_arra" to 2),
            records = mapOf("kree_arra" to 1234, "kree_arra_duo" to 4321),
            recentEvents = listOf(RecentEvent(132, "Title", "desc")),
        )
    }
}

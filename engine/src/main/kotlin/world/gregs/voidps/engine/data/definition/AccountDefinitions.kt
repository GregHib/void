package world.gregs.voidps.engine.data.definition

import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.RemotePlayers
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.previousName
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.timedLoad
import java.util.concurrent.ConcurrentHashMap

/**
 * Stores data about player accounts whether they're online or offline
 */
class AccountDefinitions(
    private val definitions: MutableMap<String, AccountDefinition> = ConcurrentHashMap(),
    val displayNames: MutableMap<String, String> = ConcurrentHashMap(),
    val clans: MutableMap<String, Clan> = ConcurrentHashMap(),
) {

    /** Lowercase names of accounts changed since [track] was called */
    @Volatile
    private var changed: MutableSet<String>? = null

    /**
     * Keeps account names which are changed from now on until [untrack], as what's being read from storage could be older
     */
    fun track(): Set<String> {
        val names = ConcurrentHashMap.newKeySet<String>()
        changed = names
        return names
    }

    fun untrack() {
        changed = null
    }

    private fun changed(accountName: String) {
        changed?.add(accountName.lowercase())
    }

    fun add(player: Player) {
        changed(player.accountName)
        displayNames[player.accountName.lowercase()] = player.name
        definitions[player.name.lowercase()] = AccountDefinition(player.accountName, player.name, player.previousName, player.passwordHash)
        clans[player.name.lowercase()] = clan(player)
    }

    /**
     * Adds or updates the friends chat of an account which may have been made or changed by another world
     */
    fun refreshClan(player: Player) = merge(emptyMap(), mapOf(player.name to clan(player))) { false }

    private fun clan(player: Player) = Clan(
        owner = player.accountName,
        ownerDisplayName = player.name,
        name = player["clan_name", ""],
        friends = player.friends,
        ignores = player.ignores,
        joinRank = ClanRank.valueOf(player["clan_join_rank", "Anyone"]),
        talkRank = ClanRank.valueOf(player["clan_talk_rank", "Anyone"]),
        kickRank = ClanRank.valueOf(player["clan_kick_rank", "Corporeal"]),
        lootRank = ClanRank.valueOf(player["clan_loot_rank", "None"]),
        coinShare = player["coin_share_setting", false],
    )

    fun update(accountName: String, newName: String, previousDisplayName: String) {
        val definition = getByAccount(accountName) ?: return
        changed(accountName)
        definitions.remove(definition.displayName.lowercase())
        definitions[newName.lowercase()] = definition
        clans.remove(previousDisplayName.lowercase())?.let {
            it.ownerDisplayName = newName
            clans[newName.lowercase()] = it
        }
        definition.displayName = newName
        definition.previousName = previousDisplayName
        displayNames[accountName.lowercase()] = newName
    }

    fun changePassword(accountName: String, passwordHash: String) {
        val definition = getByAccount(accountName) ?: return
        changed(accountName)
        definition.passwordHash = passwordHash
    }

    /**
     * Removes an account added with [add] which failed to persist
     */
    fun remove(accountName: String) {
        val displayName = displayNames.remove(accountName.lowercase())?.lowercase() ?: return
        // Another world could have given the name to someone else in the meantime
        if (definitions[displayName]?.accountName.equals(accountName, ignoreCase = true)) {
            definitions.remove(displayName)
        }
        if (clans[displayName]?.owner.equals(accountName, ignoreCase = true)) {
            clans.remove(displayName)
        }
    }

    fun clan(displayName: String) = clans[displayName.lowercase()]

    /**
     * @return null if [accountName] doesn't exist, or another account has since been given its last known display name
     */
    fun getByAccount(accountName: String): AccountDefinition? {
        val definition = get(displayNames[accountName.lowercase()] ?: return null) ?: return null
        return definition.takeIf { it.accountName.equals(accountName, ignoreCase = true) }
    }

    fun get(displayName: String) = definitions[displayName.lowercase()]

    /**
     * Whether [name] is used as a display name or account name by an account other than [except]
     * Display names can't match other accounts' names so either can identify an account without ambiguity
     */
    fun taken(name: String, except: String? = null): Boolean = listOfNotNull(get(name), getByAccount(name)).any { except == null || !it.accountName.equals(except, ignoreCase = true) }

    fun getValue(displayName: String) = definitions.getValue(displayName.lowercase())

    fun load(storage: Storage = get()): AccountDefinitions {
        timedLoad("account") {
            for ((_, definition) in storage.names()) {
                if (Worlds.isBotAccount(definition.accountName)) {
                    // Can have the same name as a player
                    continue
                }
                definitions[definition.displayName.lowercase()] = definition
            }
            for (def in definitions.values) {
                displayNames[def.accountName.lowercase()] = def.displayName
            }
            for (clan in storage.clans().values) {
                if (Worlds.isBotAccount(clan.owner)) {
                    continue
                }
                clans[clan.ownerDisplayName.lowercase()] = clan
            }
            definitions.size
        }
        return this
    }

    /**
     * Merges freshly loaded storage data into the in-memory cache so external
     * changes (website password resets, imported accounts) apply without a restart.
     * Entries whose account matches [skip] (online or mid-save) are left untouched
     * as their in-memory state may be newer than storage.
     * Add/update only; never removes entries. Must be called on the game thread.
     * @return number of definitions added or updated
     */
    fun merge(
        names: Map<String, AccountDefinition>,
        clanUpdates: Map<String, Clan>,
        skip: (accountName: String) -> Boolean,
    ): Int {
        var count = 0
        for ((_, stored) in names) {
            if (Worlds.isBotAccount(stored.accountName) || skip(stored.accountName)) {
                continue
            }
            changed(stored.accountName)
            // Players on other worlds could have changed their name since they were last saved
            val name = RemotePlayers.findByAccount(stored.accountName)?.get<String>("display_name") ?: stored.displayName
            val definition = if (name == stored.displayName) stored else stored.copy(displayName = name, previousName = stored.displayName)
            val existing = getByAccount(definition.accountName)
            if (existing == null) {
                definitions[definition.displayName.lowercase()] = definition
            } else if (existing == definition) {
                continue
            } else {
                val displayName = existing.displayName.lowercase()
                definitions.remove(displayName)
                definitions[definition.displayName.lowercase()] = existing
                existing.displayName = definition.displayName
                existing.previousName = definition.previousName
                existing.passwordHash = definition.passwordHash
                clans.remove(displayName)?.let { clans[definition.displayName.lowercase()] = it }
            }
            displayNames[definition.accountName.lowercase()] = definition.displayName
            count++
        }
        for (clan in clanUpdates.values) {
            if (Worlds.isBotAccount(clan.owner) || skip(clan.owner)) {
                continue
            }
            changed(clan.owner)
            val name = clan.ownerDisplayName.lowercase()
            val existing = clans[name]
            if (existing == null || existing.owner != clan.owner) {
                clans[name] = clan
            } else {
                existing.ownerDisplayName = clan.ownerDisplayName
                existing.name = clan.name
                existing.friends = clan.friends
                existing.ignores = clan.ignores
                existing.joinRank = clan.joinRank
                existing.talkRank = clan.talkRank
                existing.kickRank = clan.kickRank
                existing.lootRank = clan.lootRank
                existing.coinShare = clan.coinShare
            }
        }
        return count
    }
}

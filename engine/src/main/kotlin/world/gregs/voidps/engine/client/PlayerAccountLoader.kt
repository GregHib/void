package world.gregs.voidps.engine.client

import com.github.michaelbull.logging.InlineLogger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import world.gregs.voidps.engine.client.ui.Interfaces
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.data.AccountLocks
import world.gregs.voidps.engine.data.AccountManager
import world.gregs.voidps.engine.data.LobbyStorage
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Website
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.copy
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.data.definition.DisplayNames
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.name
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.event.AuditLog
import world.gregs.voidps.engine.timer.toTicks
import world.gregs.voidps.network.Response
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.ConnectionQueue
import world.gregs.voidps.network.client.Instruction
import world.gregs.voidps.network.login.AccountCreator
import world.gregs.voidps.network.login.AccountLoader
import world.gregs.voidps.network.login.AccountNames
import world.gregs.voidps.network.login.Registration
import world.gregs.voidps.network.login.protocol.encode.EmailStatus
import world.gregs.voidps.network.login.protocol.encode.login
import world.gregs.voidps.network.login.protocol.encode.loginLobby
import world.gregs.voidps.network.login.protocol.encode.sendWorldList
import world.gregs.voidps.network.login.registration.RegistrationResponse
import world.gregs.voidps.network.login.registration.RegistrationValidator
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

/**
 * Checks password is valid for a player account before logging in
 * Keeps track of the players online, prevents duplicate login attempts
 */
class PlayerAccountLoader(
    private val queue: ConnectionQueue,
    private val storage: Storage,
    private val accounts: AccountManager,
    private val saveQueue: SaveQueue,
    private val accountDefinitions: AccountDefinitions,
    private val gameContext: CoroutineDispatcher,
    private val lobbyStorage: LobbyStorage,
    private val worlds: Worlds = Worlds.Single,
    private val locks: AccountLocks = AccountLocks(),
    private val website: Website = Website(),
) : AccountLoader,
    AccountCreator {
    private val logger = InlineLogger()

    // Shared by accounts with the same remainder, one for each account would never be cleaned up
    private val refreshing = Array(64) { Mutex() }

    var update: Boolean = false

    override fun used(username: String) = accountDefinitions.get(username) != null

    override fun exists(username: String): Boolean = storage.exists(username)

    override fun password(username: String): String? = accountDefinitions.getByAccount(username)?.passwordHash

    /**
     * @return flow of instructions for the player to be controlled with
     */
    override suspend fun load(client: Client, username: String, passwordHash: String, displayMode: Int): SendChannel<Instruction>? {
        val username = storedName(username)
        try {
            if (update) {
                client.disconnect(Response.GAME_UPDATE)
                return null
            }
            return claimed(client, username, toLobby = false) { loadWorld(client, username, passwordHash, displayMode) }
        } catch (e: IllegalStateException) {
            logger.trace(e) { "Error loading player account" }
            client.disconnect(Response.COULD_NOT_COMPLETE_LOGIN)
            return null
        }
    }

    private suspend fun loadWorld(client: Client, username: String, passwordHash: String, displayMode: Int): SendChannel<Instruction>? {
        val save = storage.load(username)
        if (save != null && !allowed(client, save, passwordHash)) {
            return null
        }
        var player = save?.toPlayer()
        if (player == null) {
            if (!Settings["development.accountCreation", false]) {
                client.disconnect(Response.INVALID_CREDENTIALS)
                return null
            }
            player = accounts.create(username, passwordHash)
            if (worlds.shared) {
                if (!reserveName(player)) {
                    client.disconnect(Response.INVALID_CREDENTIALS)
                    return null
                }
                // Other worlds only know about accounts which have been saved
                if (!storage.create(player.copy())) {
                    // Someone else has just registered it, their password has to be checked first
                    client.disconnect(Response.COULD_NOT_COMPLETE_LOGIN)
                    return null
                }
                worlds.send("account", username)
            }
        }
        separateName(player)
        if (worlds.shared) {
            withContext(gameContext) { accountDefinitions.refreshClan(player) }
        }
        updateLastLogin(player, client)
        logger.info { "Player $username loaded and queued for login." }
        connect(player, client, displayMode)
        return player.instructions
    }

    override suspend fun loadLobby(client: Client, username: String, passwordHash: String): SendChannel<Instruction>? {
        if (update) {
            client.disconnect(Response.GAME_UPDATE)
            return null
        }
        val username = storedName(username)
        return claimed(client, username, toLobby = true) { joinLobby(client, username, passwordHash) }
    }

    /**
     * Holds the session of [username] while they're logged in with [load], giving it up again if they couldn't be
     */
    private suspend fun claimed(client: Client, username: String, toLobby: Boolean, load: suspend () -> SendChannel<Instruction>?): SendChannel<Instruction>? {
        if (!departed(client, username, toLobby)) {
            return null
        }
        if (!lock(username)) {
            transferring(client)
            return null
        }
        try {
            if (!claim(client, username)) {
                return null
            }
            var instructions: SendChannel<Instruction>? = null
            try {
                instructions = load()
                return instructions
            } finally {
                if (instructions == null && !online(username)) {
                    worlds.release(username)
                }
            }
        } finally {
            locks.unlock(username)
        }
    }

    /**
     * Whether they got in before something went wrong, in which case logging out gives up their session
     */
    private suspend fun online(username: String) = withContext(NonCancellable + gameContext) {
        Players.findByAccount(username) != null || Lobby.findByAccount(username) != null
    }

    private suspend fun lock(username: String): Boolean {
        var waited = 0L
        while (!locks.tryLock(username)) {
            if (waited >= CLAIM_MS) {
                return false
            }
            delay(WAIT_MS)
            waited += WAIT_MS
        }
        return true
    }

    private suspend fun joinLobby(client: Client, username: String, passwordHash: String): SendChannel<Instruction>? {
        var save = storage.load(username)
        if (save == null) {
            if (!Settings["development.accountCreation", false]) {
                client.disconnect(Response.INVALID_CREDENTIALS)
                return null
            }
            create(username, passwordHash, displayName = null, client.address)
            save = storage.load(username)
        }
        if (save == null) {
            client.disconnect(Response.COULD_NOT_COMPLETE_LOGIN)
            return null
        }
        if (!allowed(client, save, passwordHash)) {
            return null
        }
        val player = save.toPlayer()
        separateName(player)
        if (worlds.shared) {
            withContext(gameContext) { accountDefinitions.refreshClan(player) }
        }
        connectLobby(player, client)
        return player.instructions
    }

    /**
     * @param passwordHash the password was checked against, a new one if there wasn't an account yet. It can have been
     * changed or the account registered by someone else since.
     * @return false if the [client] was turned away
     */
    private suspend fun allowed(client: Client, save: PlayerSave, passwordHash: String): Boolean {
        // Without other worlds storage can still be changed from outside, which logins only follow after a reload
        val checked = save.password == passwordHash || !worlds.shared && password(save.name) == passwordHash
        if (!checked) {
            client.disconnect(Response.INVALID_CREDENTIALS)
            return false
        }
        if (banned(save.variables)) {
            client.disconnect(Response.ACCOUNT_DISABLED)
            return false
        }
        return true
    }

    private suspend fun connectLobby(player: Player, client: Client) {
        val details = website.details(player.accountName)
        player.client = client
        player.interfaces = Interfaces(player)
        client.onDisconnecting {
            worlds.leaving(player.accountName)
            withContext(gameContext) {
                if (player in Lobby) {
                    // While still in the lobby as others are told where they left from
                    Despawn.lobby(player)
                    Lobby.remove(player)
                    // Others can change them too, by kicking them from a channel
                    lobbyStorage.save(player)
                }
            }
            lobbyStorage.await(player.accountName)
            // After anyone editing the account, who needs the session to save it
            locks.lock(player.accountName)
            try {
                worlds.release(player.accountName)
            } finally {
                locks.unlock(player.accountName)
            }
        }
        withContext(gameContext) {
            client.loginLobby(
                displayName = player.name,
                rights = player.rights.ordinal,
                member = World.members,
                email = when {
                    AccountNames.isEmail(player.accountName) || details?.email == "registered" -> EmailStatus.Registered
                    details?.email == "pending" -> EmailStatus.Pending
                    else -> EmailStatus.Unregistered
                },
                recoveryDay = details?.recoveryDate?.let { day(LocalDate.parse(it)) } ?: 0,
                unreadMessages = details?.unreadMessages ?: 0,
                playtime = player["playtime", 0],
                lastLoginDay = player["last_login_day", 0],
                lastLoginAddress = ipv4(player["last_login_address", ""]),
                world = Settings.world,
                address = Settings["world.address", ""],
            )
            updateLastLogin(player, client)
            Lobby.add(player)
            player.start("lobby_timeout", TimeUnit.HOURS.toTicks(1))
            client.sendWorldList(worlds.list())
            val message = details?.message ?: Settings["world.lobby.message", ""]
            if (message.isNotBlank()) {
                player["lobby_message"] = message
                player.start("lobby_loading", TimeUnit.SECONDS.toTicks(3))
            }
            Spawn.lobby(player)
            client.flush()
            lobbyStorage.save(player)
        }
        logger.info { "Player logged in to the lobby ${player.accountName}." }
        AuditLog.event(player, "connected_lobby")
    }

    /**
     * Players switching between worlds and the lobby reconnect before they've finished leaving, so wait for them to be
     * removed and saved otherwise their account would be loaded without their latest changes.
     * @return false if the [client] was turned away
     */
    private suspend fun departed(client: Client, username: String, toLobby: Boolean): Boolean {
        val departed = withTimeoutOrNull(DEPART_MS) {
            lobbyStorage.await(username)
            while (saveQueue.saving(username) || withContext(gameContext) { Players.findByAccount(username) != null }) {
                delay(WAIT_MS)
            }
            true
        } ?: false
        if (!departed && (saveQueue.saving(username) || lobbyStorage.saving(username))) {
            transferring(client)
            return false
        }
        if (!departed && toLobby) {
            client.disconnect(Response.ACCOUNT_ONLINE)
            return false
        }
        return true
    }

    /**
     * Never cancelled while claiming, as the session could be held without anyone knowing to give it up
     * @return false if the [client] was turned away
     */
    private suspend fun claim(client: Client, username: String): Boolean {
        var waited = 0L
        var claim: Worlds.Claim
        while (true) {
            val start = System.currentTimeMillis()
            claim = worlds.claim(username)
            waited += System.currentTimeMillis() - start
            if (!(claim == Worlds.Claim.Leaving && waited < CLAIM_MS || claim == Worlds.Claim.Online && waited < NOTICE_MS)) {
                break
            }
            delay(WAIT_MS)
            waited += WAIT_MS
        }
        when (claim) {
            Worlds.Claim.Granted, Worlds.Claim.Held -> return true
            Worlds.Claim.Online -> client.disconnect(Response.ACCOUNT_ONLINE)
            Worlds.Claim.Leaving -> transferring(client)
        }
        return false
    }

    /**
     * The client counts down before trying again, in units of 1.2 seconds with 3 added
     */
    private suspend fun transferring(client: Client) = client.disconnect(Response.TRANSFERRING_PROFILE, 0)

    override suspend fun refresh(username: String) {
        if (!worlds.shared) {
            return
        }
        // One at a time for each account, otherwise what was read first could be merged last
        refreshing[username.lowercase().hashCode().mod(refreshing.size)].withLock {
            // Other worlds' messages arrive on the game thread, which can't wait for the database
            val definition = withContext(Dispatchers.IO) { storage.name(username) } ?: return
            withContext(gameContext) {
                accountDefinitions.merge(mapOf(username to definition), emptyMap()) { account ->
                    saveQueue.saving(account) || Players.findByAccount(account) != null || Lobby.any { it.accountName == account }
                }
            }
        }
    }

    /**
     * Players can type their name in a different case than their account was created with
     */
    private fun storedName(username: String) = accountDefinitions.getByAccount(username)?.accountName ?: username

    private fun updateLastLogin(player: Player, client: Client) {
        player["last_login_day"] = day(LocalDate.now(ZoneOffset.UTC))
        player["last_login_address"] = client.address
    }

    /**
     * The client counts days from 27 February 2002
     */
    private fun day(date: LocalDate) = date.toEpochDay().toInt() - 11745

    private fun ipv4(address: String): Int {
        val parts = address.split('.').map { it.toIntOrNull() ?: return 0 }
        if (parts.size != 4 || parts.any { it !in 0..255 }) {
            return 0
        }
        return parts.fold(0) { value, part -> (value shl 8) or part }
    }

    override fun available(email: String): Int {
        if (!Settings["accounts.registration", false]) {
            return RegistrationResponse.REFUSED
        }
        if (accountDefinitions.getByAccount(email) != null) {
            return RegistrationResponse.EMAIL_IN_USE
        }
        return RegistrationResponse.SUCCESS
    }

    /**
     * Creates an account registered from the login screen; the email is the account name
     */
    override suspend fun create(registration: Registration): Int {
        if (!Settings["accounts.registration", false]) {
            return RegistrationResponse.REFUSED
        }
        return create(registration.email, registration.passwordHash, displayName = null, registration.hostname)
    }

    /**
     * Creates and persists an account regardless of the client registration setting, e.g. for the web api.
     * Username account names double as the display name; email account names use [displayName] when given,
     * otherwise they're given a placeholder and pick their own on first login.
     * @return a [RegistrationResponse] code
     */
    suspend fun create(accountName: String, passwordHash: String, displayName: String?, hostname: String): Int {
        val name = AccountNames.normalise(accountName)
        // Checking and reserving the name together on the game thread stops two requests registering the same name
        val player = withContext(gameContext) {
            if (accountDefinitions.taken(name) || displayName != null && accountDefinitions.taken(displayName)) {
                return@withContext null
            }
            val player = accounts.create(name, passwordHash, displayName)
            accountDefinitions.add(player)
            player
        } ?: return RegistrationResponse.EMAIL_IN_USE
        try {
            val placeholder = player.name
            val reserved = !worlds.shared || reserveName(player)
            if (!reserved || player.name != placeholder) {
                withContext(gameContext) {
                    accountDefinitions.remove(name)
                    if (reserved) {
                        accountDefinitions.add(player)
                    }
                }
            }
            if (!reserved) {
                return RegistrationResponse.EMAIL_IN_USE
            }
            if (!storage.create(player.copy())) {
                discard(player)
                // Made by another world without this one knowing
                refresh(name)
                return RegistrationResponse.EMAIL_IN_USE
            }
        } catch (e: Exception) {
            logger.error(e) { "Failed to create account for $name." }
            discard(player)
            return RegistrationResponse.UNAVAILABLE
        }
        worlds.send("account", name)
        AuditLog.info("registered $name from $hostname")
        logger.info { "Account registered for $name." }
        return RegistrationResponse.SUCCESS
    }

    private suspend fun discard(player: Player) {
        withContext(gameContext) { accountDefinitions.remove(player.accountName) }
        worlds.releaseName(player.name, player.accountName)
    }

    /**
     * Players could once pick the name of someone else's account, they have to pick another as names identify players
     */
    private suspend fun separateName(player: Player) {
        val namesake = accountDefinitions.namesake(player) ?: return
        if (worlds.shared) {
            // Either could have changed theirs on another world
            refresh(namesake.accountName)
            refresh(player.accountName)
            if (accountDefinitions.namesake(player) == null) {
                return
            }
        }
        val previous = player.name
        val base = DisplayNames.sanitise(RegistrationValidator.localPart(player.accountName))
        player["choose_name"] = true
        player["display_name"] = DisplayNames.unique(base) { accountDefinitions.taken(it, except = player.accountName) }
        if (worlds.shared) {
            reserveName(player)
        }
        withContext(gameContext) {
            accountDefinitions.update(player.accountName, player.name, previous)
            accountDefinitions.refreshClan(player)
        }
        logger.info { "Player ${player.accountName} had the same name as another account, changed to ${player.name}." }
    }

    /**
     * Gives players who are yet to pick a name another placeholder if theirs is used on another world
     * @return false if the name [player] should have belongs to someone else
     */
    private suspend fun reserveName(player: Player): Boolean {
        val tried = mutableSetOf<String>()
        while (!worlds.reserveName(player.name, player.accountName)) {
            if (!player["choose_name", false]) {
                return false
            }
            tried.add(player.name.lowercase())
            val base = DisplayNames.sanitise(RegistrationValidator.localPart(player.accountName))
            player["display_name"] = DisplayNames.unique(base) { it.lowercase() in tried || accountDefinitions.taken(it) }
        }
        return true
    }

    private fun banned(variables: Map<String, Any>): Boolean {
        val until = (variables["banned_until"] as? Number)?.toInt() ?: return false
        return until > (System.currentTimeMillis() / 1000).toInt()
    }

    suspend fun connect(player: Player, client: Client, displayMode: Int = 0, viewport: Boolean = true) {
        accounts.setup(player, client, displayMode, viewport)
        withContext(gameContext) {
            queue.await()
            val existing = Players.findByAccount(player.accountName)
            if (existing != null) {
                logger.warn { "Logging out stale session for ${player.accountName} before login." }
                accounts.logout(existing, safely = false)
                client.disconnect(Response.ACCOUNT_ONLINE)
                return@withContext
            }
            if (!accounts.index(player)) {
                logger.warn { "Error setting up account" }
                worlds.release(player.accountName)
                client.disconnect(Response.WORLD_FULL)
                return@withContext
            }
            logger.info { "${if (viewport) "Player" else "Bot"} logged in ${player.accountName} index ${player.index}." }
            client.login(player.name, player.index, player.rights.ordinal, member = World.members, membersWorld = World.members)
            accounts.spawn(player, client)
            AuditLog.event(player, "connected", player.tile)
        }
    }

    private companion object {
        private const val WAIT_MS = 50L

        // The client starts a new connection if it hasn't had a response after 5 seconds
        private const val DEPART_MS = 3_000L
        private const val CLAIM_MS = 1_500L

        /** Long enough for another world to say an account is leaving */
        private const val NOTICE_MS = 500L
    }
}

package world.gregs.voidps.engine.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import world.gregs.voidps.engine.data.definition.AccountDefinitions
import world.gregs.voidps.engine.entity.character.player.Lobby
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players

/**
 * Changes accounts whether their player is online or offline.
 * Online players are edited in memory and queued for saving; offline accounts are edited in [storage],
 * or in the save queue if their player has only just logged out, and their [definitions] entry is kept in step.
 * Players in the lobby are both, as only part of their account is saved from there.
 */
class AccountStorage(
    private val storage: OfflineStorage,
    private val saveQueue: SaveQueue,
    private val definitions: AccountDefinitions,
    private val gameContext: CoroutineDispatcher,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val worlds: Worlds = Worlds.Single,
    private val locks: AccountLocks = AccountLocks(),
) {

    /**
     * Applies [online] to the player on the game thread if they're logged in, otherwise [offline] to their save on [io].
     * Both are needed as a player can log in or out while their save is being written.
     * @return false if no account named [accountName] exists
     */
    suspend fun edit(accountName: String, online: suspend (Player) -> Unit, offline: (PlayerSave) -> PlayerSave): Boolean = locked(accountName) { change(it, online, offline) { name -> claim(name) } }

    /**
     * Applies [change] to the save of someone who used the lobby of this world
     * @return false if they've started using another world since, or no account named [accountName] exists
     */
    suspend fun editLobby(accountName: String, change: (PlayerSave) -> PlayerSave): Boolean = locked(accountName) { change(it, online = {}, change) { name -> if (holds(name)) false else null } }

    private suspend fun locked(accountName: String, edit: suspend (name: String) -> Boolean): Boolean {
        val name = definitions.getByAccount(accountName)?.accountName ?: return false
        locks.lock(name)
        try {
            return edit(name)
        } finally {
            locks.unlock(name)
        }
    }

    /**
     * @param claim whether the session needs to be released afterwards, or null to leave the account alone
     */
    private suspend fun change(name: String, online: suspend (Player) -> Unit, offline: (PlayerSave) -> PlayerSave, claim: suspend (name: String) -> Boolean?): Boolean {
        if (withContext(gameContext) { editLive(name, online, offline) }) {
            saveQueue.announce(name)
            return true
        }
        val claimed = claim(name) ?: return false
        val save = try {
            withContext(io) { storage.edit(name, offline) } ?: return false
        } finally {
            if (claimed) {
                worlds.release(name)
            }
        }
        withContext(gameContext) {
            // Logged in or out while the save was being written so their copy will overwrite it
            if (!editLive(name, online, offline)) {
                Lobby.findByAccount(name)?.let { online(it) }
                update(save)
            }
        }
        saveQueue.announce(name)
        return true
    }

    /**
     * Accounts can only be edited by the world holding their session, so anyone using it on another is logged out first
     * @return whether the session needs to be released afterwards
     */
    private suspend fun claim(name: String): Boolean {
        var kick = 0
        repeat(CLAIM_ATTEMPTS) { attempt ->
            when (worlds.claim(name, edit = true)) {
                Worlds.Claim.Granted -> return true
                Worlds.Claim.Held -> return false
                Worlds.Claim.Online -> if (attempt >= kick) {
                    worlds.send("kick", name)
                    // Again after a while in case it got lost
                    kick = attempt + KICK_ATTEMPTS
                }
                Worlds.Claim.Leaving -> {}
            }
            delay(CLAIM_DELAY_MS)
        }
        throw IllegalStateException("Account $name is in use on another world.")
    }

    /**
     * Whether this world has had the session of account [name] all along
     */
    private suspend fun holds(name: String): Boolean {
        val claim = worlds.claim(name, edit = true)
        if (claim == Worlds.Claim.Granted) {
            worlds.release(name)
        }
        return claim == Worlds.Claim.Held
    }

    /**
     * Edits an online player or a save still waiting to be written
     */
    private suspend fun editLive(name: String, online: suspend (Player) -> Unit, offline: (PlayerSave) -> PlayerSave): Boolean {
        val player = Players.findByAccount(name)
        if (player != null && !player["logout_saved", false]) {
            online(player)
            if (!player["logged_out", false]) {
                // Logging out saves them as well
                saveQueue.save(player)
            }
            update(player.copy())
            return true
        }
        val save = saveQueue.edit(name, offline) ?: return false
        update(save)
        return true
    }

    /**
     * Keeps the definition, which logins are checked against, matching the saved password and display name
     */
    private fun update(save: PlayerSave) {
        val definition = definitions.getByAccount(save.name) ?: return
        definitions.changePassword(save.name, save.password)
        val displayName = save.variables["display_name"] as? String ?: save.name
        if (displayName != definition.displayName) {
            definitions.update(save.name, displayName, definition.displayName)
        }
    }

    private companion object {
        private const val CLAIM_DELAY_MS = 100L
        private const val CLAIM_ATTEMPTS = 100
        private const val KICK_ATTEMPTS = 10
    }
}

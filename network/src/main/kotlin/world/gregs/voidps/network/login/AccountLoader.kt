package world.gregs.voidps.network.login

import kotlinx.coroutines.channels.SendChannel
import world.gregs.voidps.network.Response
import world.gregs.voidps.network.client.Client
import world.gregs.voidps.network.client.Instruction

/**
 * Loads and checks existing accounts
 */
interface AccountLoader {
    fun used(username: String): Boolean

    fun exists(username: String): Boolean

    fun password(username: String): String?

    /**
     * Updates what's known about an account in case it was changed by another world
     */
    suspend fun refresh(username: String) {
    }

    suspend fun load(client: Client, username: String, passwordHash: String, displayMode: Int): SendChannel<Instruction>?

    /**
     * Logs an account in to the lobby instead of the world
     */
    suspend fun loadLobby(client: Client, username: String, passwordHash: String): SendChannel<Instruction>? {
        client.disconnect(Response.LOGIN_SERVER_REJECTED_SESSION)
        return null
    }
}

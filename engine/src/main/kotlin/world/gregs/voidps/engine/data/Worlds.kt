package world.gregs.voidps.engine.data

import world.gregs.voidps.engine.client.worldList
import world.gregs.voidps.engine.data.exchange.ExchangeMarket
import world.gregs.voidps.network.login.LoginAttempts
import world.gregs.voidps.network.login.protocol.encode.WorldListing

/**
 * The worlds which share accounts with this one.
 * An account can only be used by the world holding its session, which it has to claim before loading the account and
 * keeps until the account has been saved for the last time.
 */
interface Worlds {

    /**
     * Whether accounts can be used by other worlds
     */
    val shared: Boolean

    /**
     * Joins the other worlds
     */
    fun start()

    /**
     * Gives up every session and leaves, call once everything has been saved
     */
    fun stop()

    /**
     * Worlds shown in the lobby, including those which are offline
     */
    fun list(): List<WorldListing>

    /**
     * Id of the world [account] was last known to be using
     */
    fun world(account: String): Int?

    /**
     * @param edit only to change the account while nobody is using it, someone still leaving this world carries on doing so
     */
    suspend fun claim(account: String, edit: Boolean = false): Claim

    /**
     * [account] is logging out but still has to be saved before it can be used elsewhere
     */
    fun leaving(account: String)

    fun release(account: String)

    /**
     * Sends a message to every other world, or only [world]
     */
    fun send(type: String, vararg args: String, world: Int = 0)

    /**
     * Handles messages of a [type] from other worlds on the game thread, or [MISSED] when there could have been some before
     */
    fun receive(type: String, handler: (args: List<String>) -> Unit)

    /**
     * Tells other worlds about someone using this one, until their account is released
     */
    fun share(player: SharedPlayer)

    /**
     * Handles someone starting to use, changing on or leaving (null) another world on the game thread
     */
    fun changed(handler: (account: String, player: SharedPlayer?) -> Unit)

    /**
     * Account name for a bot called [name], every world has its own bots so they can't share accounts
     */
    fun botAccount(name: String): String

    /**
     * Keeps display [name] for [account], so nobody on another world can take it before both worlds know.
     * Continues on the game thread, even if it fails.
     * @return false if another account has it
     */
    suspend fun reserveName(name: String, account: String): Boolean

    /**
     * Gives up a [name] kept with [reserveName] which [account] wasn't given after all
     */
    suspend fun releaseName(name: String, account: String)

    fun loginAttempts(): LoginAttempts

    /**
     * Grand Exchange with the offers of every world, if accounts are shared
     */
    fun exchange(): ExchangeMarket?

    enum class Claim {
        /** Session is now held by this world */
        Granted,

        /** Session was already held by this world */
        Held,

        /** Another world hasn't finished saving the account */
        Leaving,

        /** Account is in use on another world */
        Online,
    }

    companion object {
        const val MISSED = "missed"
        private const val BOT_PREFIX = "shared_bot_"

        /**
         * Longer than any username a player could log in with
         */
        fun botPrefix(world: Int) = "$BOT_PREFIX$world:"

        fun isBotAccount(account: String) = account.startsWith(BOT_PREFIX) && ':' in account
    }

    /**
     * A world on its own
     */
    object Single : Worlds {
        override val shared = false

        override fun start() {
        }

        override fun stop() {
        }

        override fun list() = worldList()

        override fun world(account: String): Int? = null

        override suspend fun claim(account: String, edit: Boolean) = if (edit) Claim.Held else Claim.Granted

        override fun leaving(account: String) {
        }

        override fun release(account: String) {
        }

        override fun send(type: String, vararg args: String, world: Int) {
        }

        override fun receive(type: String, handler: (args: List<String>) -> Unit) {
        }

        override fun share(player: SharedPlayer) {
        }

        override fun changed(handler: (account: String, player: SharedPlayer?) -> Unit) {
        }

        override fun botAccount(name: String) = name

        override suspend fun reserveName(name: String, account: String) = true

        override suspend fun releaseName(name: String, account: String) {
        }

        override fun loginAttempts() = LoginAttempts()

        override fun exchange(): ExchangeMarket? = null
    }
}

package world.gregs.voidps.engine.data.exchange

/**
 * Grand Exchange shared between worlds, where one of them at a time matches the offers of all.
 *
 * - [submit] files an offer with the leading world once the player who made it has been saved without the items.
 * - The leading world [poll]s for offers, matches them and [commit]s the outcome in one go.
 * - Everyone's world applies the [fills] of their offers, in order and remembering the last one with the player's save.
 *
 * Whenever a world stops, each step is either repeated without effect or carried on by another world.
 */
interface ExchangeMarket {

    /**
     * Whether there's an [id] for another offer, which there might not be for long if the database can't be reached
     */
    fun ready(): Boolean

    /**
     * An offer id no other world will use
     */
    fun id(): Int

    /**
     * Files an offer, does nothing if it has been before, was cancelled or if the player hasn't been saved with it
     */
    fun submit(request: ExchangeRequest, submitted: () -> Unit)

    /**
     * Ends an [offer] whether it has been submitted yet or not
     */
    fun cancel(account: String, offer: Int)

    /**
     * Reads what has happened to the offers of [account] since the fill numbered [after]
     */
    fun fills(account: String, after: Int, handler: (List<ExchangeFill>) -> Unit)

    /**
     * Keeps the [offers] of an active player from expiring
     * @param expired called with those which already have
     */
    fun active(account: String, offers: Set<Int>, expired: (Set<Int>) -> Unit)

    fun start(world: World)

    /**
     * Requests which have arrived since last called, only while leading
     */
    fun poll(): List<ExchangeRequest>

    fun commit(changes: ExchangeChanges)

    /**
     * Forgets everything not committed, for this or another world to start matching again from what was
     */
    fun resign()

    fun commitPrices(prices: Map<String, Int>)

    /**
     * Called on the game thread
     */
    interface World {
        /**
         * This world has become the one to match offers
         */
        fun lead(limits: List<ExchangeLimit>)

        /**
         * Another world is matching offers now, or changes couldn't be saved. Everything not committed is forgotten.
         */
        fun follow()

        /**
         * There are new [fills] for [account]
         */
        fun filled(account: String)

        fun active(account: String)

        fun prices(prices: Map<String, Int>)
    }
}

/**
 * @param number identifies the request to the [ExchangeMarket]
 */
data class ExchangeRequest(
    val type: Type,
    val offer: Int,
    val account: String,
    val item: String = "",
    val amount: Int = 0,
    val price: Int = 0,
    val number: Int = 0,
) {
    enum class Type { Cancel, Buy, Sell }
}

/**
 * Part of an [offer] which was traded at [price], or if [cancelled] that nothing more will be
 */
data class ExchangeFill(
    val offer: Int,
    val account: String,
    val amount: Int,
    val price: Int,
    val cancelled: Boolean = false,
    val number: Int = 0,
)

data class ExchangeLimit(val account: String, val item: String, val amount: Int, val timestamp: Long)

/**
 * Outcome of matching [requests]
 * @param open what's left of the offers involved
 * @param closed ids of offers which are finished
 * @param limits the total each player has bought of an item
 */
data class ExchangeChanges(
    val requests: List<ExchangeRequest>,
    val fills: List<ExchangeFill>,
    val open: List<Open>,
    val closed: List<Int>,
    val limits: List<ExchangeLimit>,
) {
    data class Open(val offer: OpenOffer, val item: String, val price: Int, val sell: Boolean)

    fun isEmpty() = requests.isEmpty() && fills.isEmpty() && open.isEmpty() && closed.isEmpty()
}

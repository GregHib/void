package world.gregs.voidps.storage

import com.github.michaelbull.logging.InlineLogger
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.exceptions.ExposedSQLException
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.transactions.transaction
import world.gregs.voidps.engine.data.AbuseReport
import world.gregs.voidps.engine.data.Offence
import world.gregs.voidps.engine.data.PlayerSave
import world.gregs.voidps.engine.data.RecentEvent
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.data.Worlds
import world.gregs.voidps.engine.data.config.AccountDefinition
import world.gregs.voidps.engine.data.exchange.*
import world.gregs.voidps.engine.entity.character.player.chat.clan.Clan
import world.gregs.voidps.engine.entity.character.player.chat.clan.ClanRank
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.storage.DatabaseWorlds.Companion.locking
import world.gregs.voidps.type.Tile
import java.sql.Connection
import java.util.*
import java.util.concurrent.TimeUnit

/**
 * @param world id when accounts are shared with other worlds, which limits saves to accounts this world has the session of
 */
class DatabaseStorage(private val world: Int? = null) : Storage {
    private val logger = InlineLogger()
    private val variableNames = setOf("clan_name", "display_name", "clan_join_rank", "clan_talk_rank", "clan_kick_rank", "clan_loot_rank", "coin_share_setting")

    override fun names(): Map<String, AccountDefinition> = reading {
        val display = VariablesTable.alias("display_name")
        val history = VariablesTable.alias("name_history")
        AccountsTable
            .leftJoin(display) {
                AccountsTable.id eq display[VariablesTable.playerId] and
                    (display[VariablesTable.name] eq stringLiteral("display_name"))
            }
            .leftJoin(history) {
                AccountsTable.id eq history[VariablesTable.playerId] and
                    (history[VariablesTable.name] eq stringLiteral("name_history"))
            }
            .select(
                AccountsTable.name,
                AccountsTable.passwordHash,
                AccountsTable.friends,
                AccountsTable.ranks,
                AccountsTable.ignores,
                display[VariablesTable.string],
                history[VariablesTable.stringList],
            )
            .associate { row ->
                val accountName = row[AccountsTable.name]
                val displayName = row.getOrNull(display[VariablesTable.string]) ?: accountName
                val previousName = row.getOrNull(history[VariablesTable.stringList])?.lastOrNull() ?: ""
                accountName.lowercase() to AccountDefinition(accountName, displayName, previousName, row[AccountsTable.passwordHash])
            }
    }

    override fun name(accountName: String): AccountDefinition? = reading {
        val account = AccountsTable
            .select(AccountsTable.id, AccountsTable.name, AccountsTable.passwordHash)
            .where { LowerCase(AccountsTable.name) eq accountName.lowercase() }
            .singleOrNull() ?: return@reading null
        val variables = VariablesTable
            .select(VariablesTable.name, VariablesTable.string, VariablesTable.stringList)
            .where { (VariablesTable.playerId eq account[AccountsTable.id]) and (VariablesTable.name inList listOf("display_name", "name_history")) }
            .associateBy { it[VariablesTable.name] }
        val name = account[AccountsTable.name]
        AccountDefinition(
            accountName = name,
            displayName = variables["display_name"]?.get(VariablesTable.string) ?: name,
            previousName = variables["name_history"]?.get(VariablesTable.stringList)?.lastOrNull() ?: "",
            passwordHash = account[AccountsTable.passwordHash],
        )
    }

    override fun clans(): Map<String, Clan> = reading {
        val names = CustomFunction<List<String>>("ARRAY_AGG", ArrayColumnType(VarCharColumnType()), VariablesTable.name).alias("variable_names")
        val strings = CustomFunction<List<String>>("ARRAY_AGG", ArrayColumnType(VarCharColumnType()), VariablesTable.string).alias("string_values")
        val booleans = CustomFunction<List<Boolean>>("ARRAY_AGG", ArrayColumnType(VarCharColumnType()), VariablesTable.boolean).alias("bool_values")
        AccountsTable
            .leftJoin(VariablesTable) { (AccountsTable.id eq VariablesTable.playerId) and (VariablesTable.name inList variableNames) }
            .select(AccountsTable.id, AccountsTable.name, AccountsTable.friends, AccountsTable.ignores, AccountsTable.ranks, names, strings, booleans)
            .groupBy(AccountsTable.id)
            .associate { row ->
                val variables: Map<String, Any> = row[names].mapIndexed { index, s -> s to if (s == "coin_share_setting") row[booleans][index] else row[strings][index] }.toMap()
                val accountName = row[AccountsTable.name]
                val displayName = variables["display_name"] as? String ?: accountName
                accountName.lowercase() to Clan(
                    owner = accountName,
                    ownerDisplayName = displayName,
                    name = variables["clan_name"] as? String ?: "",
                    friends = row[AccountsTable.friends].zip(row[AccountsTable.ranks]) { friend, rank -> friend to ClanRank.valueOf(rank) }.toMap(),
                    ignores = row[AccountsTable.ignores],
                    joinRank = (variables["clan_join_rank"] as? String)?.let { ClanRank.valueOf(it) } ?: ClanRank.Anyone,
                    talkRank = (variables["clan_talk_rank"] as? String)?.let { ClanRank.valueOf(it) } ?: ClanRank.Anyone,
                    kickRank = (variables["clan_kick_rank"] as? String)?.let { ClanRank.valueOf(it) } ?: ClanRank.Corporeal,
                    lootRank = (variables["clan_loot_rank"] as? String)?.let { ClanRank.valueOf(it) } ?: ClanRank.None,
                    coinShare = variables["coin_share_setting"] as? Boolean ?: false,
                )
            }
    }

    override fun offers(days: Int): OpenOffers = reading {
        val buyByItem: MutableMap<String, TreeMap<Int, MutableList<OpenOffer>>> = mutableMapOf()
        val sellByItem: MutableMap<String, TreeMap<Int, MutableList<OpenOffer>>> = mutableMapOf()
        val offers = OpenOffers(sellByItem, buyByItem)
        val query = (ActiveOffersTable innerJoin AccountsTable).selectAll()
        if (days > 0) {
            val time = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days.toLong())
            query.where { ActiveOffersTable.lastActive greaterEq time }
        }
        for (row in query) {
            val id = row[ActiveOffersTable.id]
            val item = row[ActiveOffersTable.item]
            val name = row[AccountsTable.name]
            val remaining = row[ActiveOffersTable.remaining]
            val price = row[ActiveOffersTable.price]
            val coins = row[ActiveOffersTable.coins]
            val lastActive = row[ActiveOffersTable.lastActive]
            val sell = row[ActiveOffersTable.sell]
            val offer = OpenOffer(id = id, remaining = remaining, coins = coins, account = name, lastActive = lastActive)
            offers.add(id, item, price, sell, lastActive)
            (if (sell) sellByItem else buyByItem).getOrPut(item) { TreeMap() }.getOrPut(price) { mutableListOf() }.add(offer)
        }
        val maxId = OffersTable.id.max()
        for (row in OffersTable.select(maxId)) {
            val max = row[maxId]
            offers.counter = max ?: 0
        }
        offers
    }

    override fun saveClaims(claims: Map<Int, Claim>): Unit = transaction {
        ClaimsTable.deleteAll()
        ClaimsTable.batchUpsert(claims.toList(), ClaimsTable.offerId) { (id, claim) ->
            this[ClaimsTable.offerId] = id
            this[ClaimsTable.amount] = claim.amount
            this[ClaimsTable.coins] = claim.price
        }
    }

    override fun savePriceHistory(history: Map<String, PriceHistory>) = transaction {
        ItemHistoryTable.deleteAll()
        for ((item, itemHistory) in history) {
            insertAggregate(item, itemHistory.day, "day")
            insertAggregate(item, itemHistory.week, "week")
            insertAggregate(item, itemHistory.month, "month")
            insertAggregate(item, itemHistory.year, "year")
        }
    }

    private fun insertAggregate(itemId: String, aggregates: Map<Long, Aggregate>, time: String) {
        for ((stamp, agg) in aggregates) {
            ItemHistoryTable.insert {
                it[item] = itemId
                it[timestamp] = stamp
                it[timeframe] = time
                it[open] = agg.open
                it[high] = agg.high
                it[low] = agg.low
                it[close] = agg.close
                it[volume] = agg.volume
                it[count] = agg.count
                it[averageHigh] = agg.averageHigh
                it[averageLow] = agg.averageLow
                it[volumeHigh] = agg.volumeHigh
                it[volumeLow] = agg.volumeLow
            }
        }
    }

    override fun claims(): Map<Int, Claim> = reading {
        ClaimsTable.selectAll().associate { row ->
            val id = row[ClaimsTable.offerId]
            val amount = row[ClaimsTable.amount]
            val coins = row[ClaimsTable.coins]
            id to Claim(amount, coins)
        }
    }

    override fun priceHistory(): Map<String, PriceHistory> = reading {
        val history = mutableMapOf<String, PriceHistory>()
        ItemHistoryTable.selectAll().forEach { row ->
            val item = row[ItemHistoryTable.item]
            val timestamp = row[ItemHistoryTable.timestamp]
            val timeframe = row[ItemHistoryTable.timeframe]
            val open = row[ItemHistoryTable.open]
            val high = row[ItemHistoryTable.high]
            val low = row[ItemHistoryTable.low]
            val close = row[ItemHistoryTable.close]
            val volume = row[ItemHistoryTable.volume]
            val count = row[ItemHistoryTable.count]
            val averageHigh = row[ItemHistoryTable.averageHigh]
            val averageLow = row[ItemHistoryTable.averageLow]
            val volumeHigh = row[ItemHistoryTable.volumeHigh]
            val volumeLow = row[ItemHistoryTable.volumeLow]
            val priceHistory = history.getOrPut(item) { PriceHistory() }
            val frame = when (timeframe) {
                "day" -> priceHistory.day
                "week" -> priceHistory.week
                "month" -> priceHistory.month
                "year" -> priceHistory.year
                else -> throw IllegalArgumentException("Unknown timeframe '$timeframe' for item history '$item' $timestamp.")
            }
            frame[timestamp] = Aggregate(open = open, high = high, low = low, close = close, volume = volume, count = count, averageHigh = averageHigh, averageLow = averageLow, volumeHigh = volumeHigh, volumeLow = volumeLow)
        }
        history
    }

    override fun save(accounts: List<PlayerSave>) {
        if (world == null) {
            transaction { write(accounts) }
        } else {
            // Sessions are locked while saving, so worlds don't need to be isolated from each other's accounts as well
            locking { write(held(accounts, world)) }
        }
    }

    /**
     * Sees everything as it was at one moment without conflicting with accounts being saved or created, which would make
     * either of them fail when it's busy
     */
    private fun <T> reading(block: Transaction.() -> T): T = transaction(Connection.TRANSACTION_REPEATABLE_READ) { block() }

    private fun write(accounts: List<PlayerSave>) {
        if (accounts.isEmpty()) {
            return
        }
        saveAccounts(accounts)
        val names = accounts.map { it.name }
        val playerIds = AccountsTable
            .select(AccountsTable.id, AccountsTable.name)
            .where { LowerCase(AccountsTable.name) inList names.map { it.lowercase() } }
            .associate { it[AccountsTable.name].lowercase() to it[AccountsTable.id] }
        saveSections(accounts, playerIds)
    }

    /**
     * Accounts another world has claimed since, because this one stopped responding, are newer than what's here
     */
    private fun held(accounts: List<PlayerSave>, world: Int): List<PlayerSave> {
        val held = SessionsTable
            .select(SessionsTable.account)
            .where { (SessionsTable.world eq world) and (SessionsTable.account inList accounts.map { it.name.lowercase() }) }
            .orderBy(SessionsTable.account)
            .forUpdate()
            .mapTo(HashSet()) { it[SessionsTable.account] }
        val (saved, dropped) = accounts.partition { it.name.lowercase() in held || it.name.startsWith(Worlds.botPrefix(world)) }
        if (dropped.isNotEmpty()) {
            logger.warn { "Not saving accounts used by another world: ${dropped.joinToString { it.name }}" }
        }
        return saved
    }

    /**
     * Fills can be forgotten in the same transaction which saves what the player received from them
     */
    private fun removeFills(accounts: List<PlayerSave>) {
        for (save in accounts) {
            val last = save.variables["exchange_fill"] as? Int ?: continue
            ExchangeFillsTable.deleteWhere { (account eq save.name.lowercase()) and (number lessEq last) }
        }
    }

    private fun saveSections(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        saveExperience(accounts, playerIds)
        saveLevels(accounts, playerIds)
        saveVariables(accounts, playerIds)
        saveInventories(accounts, playerIds)
        saveOffers(accounts, playerIds)
        saveHistories(accounts, playerIds)
        saveKills(accounts, playerIds)
        saveRecords(accounts, playerIds)
        saveRecentEvents(accounts, playerIds)
        if (world != null) {
            removeFills(accounts)
        }
    }

    override fun saveReport(report: AbuseReport): Unit = transaction {
        ReportsTable.insert {
            it[reporter] = report.reporter
            it[reported] = report.reported
            it[rule] = report.rule
            it[ruleName] = report.ruleName
            it[mute] = report.mute
            it[suggestion] = report.suggestion
            it[time] = report.time
            it[evidence] = report.evidence
        }
    }

    override fun saveOffence(offence: Offence): Unit = transaction {
        val player = playerId(offence.account) ?: throw IllegalStateException("Unable to find account ${offence.account} to save an offence for.")
        OffencesTable.insert {
            it[playerId] = player
            it[moderator] = offence.moderator
            it[type] = offence.type
            it[rule] = offence.rule
            it[ruleName] = offence.ruleName
            it[issued] = offence.issued
            it[expires] = offence.expires
            it[blackMark] = offence.blackMark
            it[evidence] = offence.evidence
            it[lifted] = offence.lifted
        }
    }

    override fun offences(accountName: String): List<Offence> = reading {
        (OffencesTable innerJoin AccountsTable)
            .selectAll()
            .where { LowerCase(AccountsTable.name) eq accountName.lowercase() }
            .orderBy(OffencesTable.id)
            .map { row ->
                Offence(
                    account = row[AccountsTable.name],
                    moderator = row[OffencesTable.moderator],
                    type = row[OffencesTable.type],
                    rule = row[OffencesTable.rule],
                    ruleName = row[OffencesTable.ruleName],
                    issued = row[OffencesTable.issued],
                    expires = row[OffencesTable.expires],
                    blackMark = row[OffencesTable.blackMark],
                    evidence = row[OffencesTable.evidence],
                    lifted = row[OffencesTable.lifted],
                    id = row[OffencesTable.id],
                )
            }
    }

    override fun endOffences(accountName: String, type: String, time: Int): Unit = transaction {
        val player = playerId(accountName) ?: return@transaction
        OffencesTable.update({ (OffencesTable.playerId eq player) and (OffencesTable.type eq type) and OffencesTable.lifted.isNull() and (OffencesTable.expires greater time) }) {
            it[expires] = time
        }
    }

    override fun liftOffence(id: Int, time: Int): Unit = transaction {
        OffencesTable.update({ (OffencesTable.id eq id) and OffencesTable.lifted.isNull() }) {
            it[lifted] = time
        }
    }

    private fun playerId(accountName: String): Int? = AccountsTable
        .select(AccountsTable.id)
        .where { LowerCase(AccountsTable.name) eq accountName.lowercase() }
        .singleOrNull()
        ?.get(AccountsTable.id)

    override fun create(account: PlayerSave): Boolean {
        try {
            return locking {
                val lower = account.name.lowercase()
                // Names can differ in case, which the unique index doesn't stop
                exec("SELECT pg_advisory_xact_lock(hashtext(?))", listOf(TextColumnType() to lower)) {}
                val existing = AccountsTable
                    .select(AccountsTable.id)
                    .where { LowerCase(AccountsTable.name) eq lower }
                    .count()
                if (existing > 0) {
                    return@locking false
                }
                val list = listOf(account)
                saveAccounts(list)
                val playerIds = AccountsTable
                    .select(AccountsTable.id, AccountsTable.name)
                    .where { LowerCase(AccountsTable.name) eq lower }
                    .associate { it[AccountsTable.name].lowercase() to it[AccountsTable.id] }
                saveSections(list, playerIds)
                true
            }
        } catch (e: ExposedSQLException) {
            if (e.sqlState == UNIQUE_VIOLATION) {
                return false
            }
            throw e
        }
    }

    override fun exists(accountName: String): Boolean = reading {
        val lower = accountName.lowercase()
        AccountsTable
            .select(AccountsTable.id)
            .where { LowerCase(AccountsTable.name) eq lower }
            .count() > 0
    }

    override fun load(accountName: String): PlayerSave? = reading {
        val lower = accountName.lowercase()
        val playerRow = AccountsTable
            .selectAll()
            .where { LowerCase(AccountsTable.name) eq lower }
            .singleOrNull() ?: return@reading null
        val playerId = playerRow[AccountsTable.id]
        val experience = loadExperience(playerId)
        val blocked = playerRow[AccountsTable.blockedSkills]
        val levels = loadLevels(playerId)
        val looks = playerRow[AccountsTable.looks]
        val colours = playerRow[AccountsTable.colours]
        val variables = loadVariables(playerId)
        val inventories = loadInventories(playerId)
        val friends = playerRow[AccountsTable.friends]
        val ranks = playerRow[AccountsTable.ranks]
        val offers = loadOffers(playerId)
        val history = loadHistory(playerId)
        val kills = loadKills(playerId)
        val records = loadRecords(playerId)
        val recentEvents = loadRecentEvents(playerId)
        return@reading PlayerSave(
            name = playerRow[AccountsTable.name],
            password = playerRow[AccountsTable.passwordHash],
            tile = Tile(playerRow[AccountsTable.tile]),
            experience = experience,
            blocked = blocked.map { Skill.entries[it] },
            levels = levels,
            male = playerRow[AccountsTable.male],
            looks = looks.toIntArray(),
            colours = colours.toIntArray(),
            variables = variables,
            inventories = inventories,
            friends = friends.zip(ranks) { name, rank -> name to ClanRank.valueOf(rank) }.toMap(),
            ignores = playerRow[AccountsTable.ignores],
            offers = offers,
            history = history,
            kills = kills,
            records = records,
            recentEvents = recentEvents,
        )
    }

    private fun saveInventories(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        InventoriesTable.deleteWhere { playerId inList playerIds.values }
        val invData = accounts.flatMap { save -> save.inventories.toList().map { Triple(save.name, it.first, it.second) } }
        InventoriesTable.batchUpsert(invData, InventoriesTable.playerId, InventoriesTable.inventoryName) { (id, inventory, items) ->
            this[InventoriesTable.playerId] = playerIds.getValue(id.lowercase())
            this[InventoriesTable.inventoryName] = inventory
            this[InventoriesTable.items] = items.map { it.id }
            this[InventoriesTable.amounts] = items.map { it.rawValue() }
        }
    }

    private fun saveOffers(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        OffersTable.deleteWhere { playerId inList playerIds.values }
        val offerData = accounts.flatMap { save -> save.offers.withIndex().filter { !it.value.isEmpty() }.map { (index, offer) -> Triple(save.name, index, offer) } }
        OffersTable.batchUpsert(offerData, OffersTable.playerId, OffersTable.index, OffersTable.id) { (id, index, offer) ->
            this[OffersTable.playerId] = playerIds.getValue(id.lowercase())
            this[OffersTable.id] = offer.id
            this[OffersTable.index] = index
            this[OffersTable.item] = offer.item
            this[OffersTable.amount] = offer.amount
            this[OffersTable.price] = offer.price
            this[OffersTable.state] = offer.state.name
            this[OffersTable.completed] = offer.completed
            this[OffersTable.lastActive] = System.currentTimeMillis()
            this[OffersTable.coins] = offer.coins
        }
    }

    override fun saveOffers(offers: OpenOffers) = transaction {
        val playerIds = AccountsTable
            .select(AccountsTable.id, AccountsTable.name)
            .associate { it[AccountsTable.name].lowercase() to it[AccountsTable.id] }
        ActiveOffersTable.deleteAll()
        extracted(offers.buyByItem, playerIds, sell = false)
        extracted(offers.sellByItem, playerIds, sell = true)
    }

    private fun extracted(byItem: MutableMap<String, TreeMap<Int, MutableList<OpenOffer>>>, playerIds: Map<String, Int>, sell: Boolean) {
        val offerData = byItem.flatMap { (item, value) -> value.flatMap { (price, list) -> list.map { offer -> Triple(item, price, offer) } } }
        ActiveOffersTable.batchUpsert(offerData, ActiveOffersTable.playerId, ActiveOffersTable.id) { (item, price, offer) ->
            this[ActiveOffersTable.playerId] = playerIds.getValue(offer.account.lowercase())
            this[ActiveOffersTable.id] = offer.id
            this[ActiveOffersTable.item] = item
            this[ActiveOffersTable.remaining] = offer.remaining
            this[ActiveOffersTable.price] = price
            this[ActiveOffersTable.coins] = offer.coins
            this[ActiveOffersTable.lastActive] = offer.lastActive
            this[ActiveOffersTable.sell] = sell
        }
    }

    private fun saveHistories(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        PlayerHistoryTable.deleteWhere { playerId inList playerIds.values }
        val historyData = accounts.flatMap { save -> save.history.withIndex().map { Triple(save.name, it.index, it.value) } }
        PlayerHistoryTable.batchUpsert(historyData, PlayerHistoryTable.playerId, PlayerHistoryTable.index) { (id, index, history) ->
            this[PlayerHistoryTable.playerId] = playerIds.getValue(id.lowercase())
            this[PlayerHistoryTable.index] = index
            this[PlayerHistoryTable.item] = history.item
            this[PlayerHistoryTable.amount] = history.amount
            this[PlayerHistoryTable.coins] = history.coins
        }
    }

    private fun saveKills(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        KillsTable.deleteWhere { playerId inList playerIds.values }
        val killData = accounts.flatMap { save -> save.kills.map { Triple(save.name, it.key, it.value) } }
        KillsTable.batchUpsert(killData, KillsTable.playerId, KillsTable.category) { (id, category, count) ->
            this[KillsTable.playerId] = playerIds.getValue(id.lowercase())
            this[KillsTable.category] = category
            this[KillsTable.count] = count
        }
    }

    private fun saveRecords(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        RecordsTable.deleteWhere { playerId inList playerIds.values }
        val killData = accounts.flatMap { save -> save.records.map { Triple(save.name, it.key, it.value) } }
        RecordsTable.batchUpsert(killData, RecordsTable.playerId, RecordsTable.type) { (id, type, millis) ->
            this[RecordsTable.playerId] = playerIds.getValue(id.lowercase())
            this[RecordsTable.type] = type
            this[RecordsTable.millis] = millis
        }
    }

    private fun saveRecentEvents(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        RecentEventsTable.deleteWhere { playerId inList playerIds.values }
        val eventData = accounts.flatMap { save -> save.recentEvents.withIndex().map { Pair(save.name, it) } }
        RecentEventsTable.batchUpsert(eventData, RecentEventsTable.playerId, RecentEventsTable.index) { (id, event) ->
            this[RecentEventsTable.playerId] = playerIds.getValue(id.lowercase())
            this[RecentEventsTable.index] = event.index
            this[RecentEventsTable.time] = event.value.time
            this[RecentEventsTable.title] = event.value.title
            this[RecentEventsTable.description] = event.value.description
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun saveVariables(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        VariablesTable.deleteWhere { playerId inList playerIds.values }
        val varData = accounts.flatMap { save -> save.variables.toList().map { Triple(save.name, it.first, it.second) } }
        VariablesTable.batchUpsert(varData, VariablesTable.playerId, VariablesTable.name) { (id, name, value) ->
            this[VariablesTable.playerId] = playerIds.getValue(id.lowercase())
            this[VariablesTable.name] = name
            when (value) {
                is String -> {
                    this[VariablesTable.type] = TYPE_STRING
                    this[VariablesTable.string] = value
                }
                is Int -> {
                    this[VariablesTable.type] = TYPE_INT
                    this[VariablesTable.int] = value
                }
                is Boolean -> {
                    this[VariablesTable.type] = TYPE_BOOLEAN
                    this[VariablesTable.boolean] = value
                }
                is Double -> {
                    this[VariablesTable.type] = TYPE_DOUBLE
                    this[VariablesTable.double] = value
                }
                is Long -> {
                    this[VariablesTable.type] = TYPE_LONG
                    this[VariablesTable.long] = value
                }
                is List<*> -> {
                    if (value.isEmpty()) {
                        this[VariablesTable.type] = TYPE_STRING_LIST
                        this[VariablesTable.intList] = null
                    } else if (value.all { it is Int }) {
                        this[VariablesTable.type] = TYPE_INT_LIST
                        this[VariablesTable.intList] = value as List<Int>
                    } else if (value.all { it is String }) {
                        this[VariablesTable.type] = TYPE_STRING_LIST
                        this[VariablesTable.stringList] = value as List<String>
                    } else {
                        throw IllegalArgumentException("Unsupported list element type: $value")
                    }
                }
                else -> throw IllegalArgumentException("Unsupported variable type: ${value::class.simpleName}")
            }
        }
    }

    private fun saveLevels(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        LevelsTable.batchUpsert(accounts, LevelsTable.playerId) { playerSave ->
            this[LevelsTable.playerId] = playerIds.getValue(playerSave.name.lowercase())
            val levels = playerSave.levels
            this[LevelsTable.attack] = levels[0]
            this[LevelsTable.defence] = levels[1]
            this[LevelsTable.strength] = levels[2]
            this[LevelsTable.constitution] = levels[3]
            this[LevelsTable.ranged] = levels[4]
            this[LevelsTable.prayer] = levels[5]
            this[LevelsTable.magic] = levels[6]
            this[LevelsTable.cooking] = levels[7]
            this[LevelsTable.woodcutting] = levels[8]
            this[LevelsTable.fletching] = levels[9]
            this[LevelsTable.fishing] = levels[10]
            this[LevelsTable.firemaking] = levels[11]
            this[LevelsTable.crafting] = levels[12]
            this[LevelsTable.smithing] = levels[13]
            this[LevelsTable.mining] = levels[14]
            this[LevelsTable.herblore] = levels[15]
            this[LevelsTable.agility] = levels[16]
            this[LevelsTable.thieving] = levels[17]
            this[LevelsTable.slayer] = levels[18]
            this[LevelsTable.farming] = levels[19]
            this[LevelsTable.runecrafting] = levels[20]
            this[LevelsTable.hunter] = levels[21]
            this[LevelsTable.construction] = levels[22]
            this[LevelsTable.summoning] = levels[23]
            this[LevelsTable.dungeoneering] = levels[24]
        }
    }

    private fun saveExperience(accounts: List<PlayerSave>, playerIds: Map<String, Int>) {
        ExperienceTable.batchUpsert(accounts, ExperienceTable.playerId) { playerSave ->
            this[ExperienceTable.playerId] = playerIds.getValue(playerSave.name.lowercase())
            val experience = playerSave.experience
            this[ExperienceTable.attack] = experience[0]
            this[ExperienceTable.defence] = experience[1]
            this[ExperienceTable.strength] = experience[2]
            this[ExperienceTable.constitution] = experience[3]
            this[ExperienceTable.ranged] = experience[4]
            this[ExperienceTable.prayer] = experience[5]
            this[ExperienceTable.magic] = experience[6]
            this[ExperienceTable.cooking] = experience[7]
            this[ExperienceTable.woodcutting] = experience[8]
            this[ExperienceTable.fletching] = experience[9]
            this[ExperienceTable.fishing] = experience[10]
            this[ExperienceTable.firemaking] = experience[11]
            this[ExperienceTable.crafting] = experience[12]
            this[ExperienceTable.smithing] = experience[13]
            this[ExperienceTable.mining] = experience[14]
            this[ExperienceTable.herblore] = experience[15]
            this[ExperienceTable.agility] = experience[16]
            this[ExperienceTable.thieving] = experience[17]
            this[ExperienceTable.slayer] = experience[18]
            this[ExperienceTable.farming] = experience[19]
            this[ExperienceTable.runecrafting] = experience[20]
            this[ExperienceTable.hunter] = experience[21]
            this[ExperienceTable.construction] = experience[22]
            this[ExperienceTable.summoning] = experience[23]
            this[ExperienceTable.dungeoneering] = experience[24]
        }
    }

    private fun saveAccounts(accounts: List<PlayerSave>) {
        AccountsTable.batchUpsert(accounts, AccountsTable.name) { playerSave ->
            this[AccountsTable.name] = playerSave.name
            this[AccountsTable.passwordHash] = playerSave.password
            this[AccountsTable.tile] = playerSave.tile.id
            this[AccountsTable.blockedSkills] = playerSave.blocked.map { skill -> skill.ordinal }
            this[AccountsTable.male] = playerSave.male
            this[AccountsTable.looks] = playerSave.looks.toList()
            this[AccountsTable.colours] = playerSave.colours.toList()
            this[AccountsTable.ignores] = playerSave.ignores
            val friends = playerSave.friends.toList()
            this[AccountsTable.friends] = friends.map { it.first }
            this[AccountsTable.ranks] = friends.map { it.second.name }
        }
    }

    /**
     * Loads every table once and groups the rows by player, rather than querying each child table
     * per account (a dozen queries per player).
     */
    override fun accounts(): List<PlayerSave> = reading {
        val experience = ExperienceTable.selectAll().associate { it[ExperienceTable.playerId] to experience(it) }
        val levels = LevelsTable.selectAll().associate { it[LevelsTable.playerId] to levels(it) }
        val variables = VariablesTable.selectAll().groupBy({ it[VariablesTable.playerId] }, { it[VariablesTable.name] to variable(it) })
        val inventories = InventoriesTable.selectAll().groupBy({ it[InventoriesTable.playerId] }, ::inventory)
        val offers = OffersTable.selectAll().groupBy({ it[OffersTable.playerId] }, { it })
        val history = PlayerHistoryTable.selectAll().groupBy({ it[PlayerHistoryTable.playerId] }, ::history)
        val kills = KillsTable.selectAll().groupBy({ it[KillsTable.playerId] }, { it[KillsTable.category] to it[KillsTable.count] })
        val records = RecordsTable.selectAll().groupBy({ it[RecordsTable.playerId] }, { it[RecordsTable.type] to it[RecordsTable.millis] })
        val recentEvents = RecentEventsTable.selectAll().groupBy { it[RecentEventsTable.playerId] }
        AccountsTable.selectAll().map { row ->
            val playerId = row[AccountsTable.id]
            PlayerSave(
                name = row[AccountsTable.name],
                password = row[AccountsTable.passwordHash],
                tile = Tile(row[AccountsTable.tile]),
                experience = experience.getValue(playerId),
                blocked = row[AccountsTable.blockedSkills].map { Skill.entries[it] },
                levels = levels.getValue(playerId),
                male = row[AccountsTable.male],
                looks = row[AccountsTable.looks].toIntArray(),
                colours = row[AccountsTable.colours].toIntArray(),
                variables = variables[playerId]?.toMap() ?: emptyMap(),
                inventories = inventories[playerId]?.toMap() ?: emptyMap(),
                friends = row[AccountsTable.friends].zip(row[AccountsTable.ranks]) { name, rank -> name to ClanRank.valueOf(rank) }.toMap(),
                ignores = row[AccountsTable.ignores],
                offers = offers(offers[playerId] ?: emptyList()),
                history = history[playerId] ?: emptyList(),
                kills = kills[playerId]?.toMap() ?: emptyMap(),
                records = records[playerId]?.toMap() ?: emptyMap(),
                recentEvents = recentEvents(recentEvents[playerId] ?: emptyList()),
            )
        }
    }

    private fun loadExperience(playerId: Int): IntArray = experience(ExperienceTable.selectAll().where { ExperienceTable.playerId eq playerId }.first())

    private fun experience(it: ResultRow): IntArray = intArrayOf(
        it[ExperienceTable.attack],
        it[ExperienceTable.defence],
        it[ExperienceTable.strength],
        it[ExperienceTable.constitution],
        it[ExperienceTable.ranged],
        it[ExperienceTable.prayer],
        it[ExperienceTable.magic],
        it[ExperienceTable.cooking],
        it[ExperienceTable.woodcutting],
        it[ExperienceTable.fletching],
        it[ExperienceTable.fishing],
        it[ExperienceTable.firemaking],
        it[ExperienceTable.crafting],
        it[ExperienceTable.smithing],
        it[ExperienceTable.mining],
        it[ExperienceTable.herblore],
        it[ExperienceTable.agility],
        it[ExperienceTable.thieving],
        it[ExperienceTable.slayer],
        it[ExperienceTable.farming],
        it[ExperienceTable.runecrafting],
        it[ExperienceTable.hunter],
        it[ExperienceTable.construction],
        it[ExperienceTable.summoning],
        it[ExperienceTable.dungeoneering],
    )

    private fun loadLevels(playerId: Int): IntArray = levels(LevelsTable.selectAll().where { LevelsTable.playerId eq playerId }.first())

    private fun levels(it: ResultRow): IntArray = intArrayOf(
        it[LevelsTable.attack],
        it[LevelsTable.defence],
        it[LevelsTable.strength],
        it[LevelsTable.constitution],
        it[LevelsTable.ranged],
        it[LevelsTable.prayer],
        it[LevelsTable.magic],
        it[LevelsTable.cooking],
        it[LevelsTable.woodcutting],
        it[LevelsTable.fletching],
        it[LevelsTable.fishing],
        it[LevelsTable.firemaking],
        it[LevelsTable.crafting],
        it[LevelsTable.smithing],
        it[LevelsTable.mining],
        it[LevelsTable.herblore],
        it[LevelsTable.agility],
        it[LevelsTable.thieving],
        it[LevelsTable.slayer],
        it[LevelsTable.farming],
        it[LevelsTable.runecrafting],
        it[LevelsTable.hunter],
        it[LevelsTable.construction],
        it[LevelsTable.summoning],
        it[LevelsTable.dungeoneering],
    )

    private fun loadVariables(playerId: Int): Map<String, Any> = VariablesTable.selectAll().where { VariablesTable.playerId eq playerId }.associate { row ->
        row[VariablesTable.name] to variable(row)
    }

    private fun variable(row: ResultRow): Any {
        val variableType = row[VariablesTable.type]
        return when (variableType) {
            TYPE_STRING -> row[VariablesTable.string]!!
            TYPE_INT -> row[VariablesTable.int]!!
            TYPE_BOOLEAN -> row[VariablesTable.boolean]!!
            TYPE_DOUBLE -> row[VariablesTable.double]!!
            TYPE_LONG -> row[VariablesTable.long]!!
            TYPE_STRING_LIST -> ArrayList(row[VariablesTable.stringList] ?: emptyList())
            TYPE_INT_LIST -> ArrayList(row[VariablesTable.intList]!!)
            else -> throw IllegalArgumentException("Unsupported variable type: $variableType")
        }
    }

    private fun loadInventories(playerId: Int): Map<String, Array<Item>> = InventoriesTable.selectAll().where { InventoriesTable.playerId eq playerId }.associate(::inventory)

    private fun inventory(row: ResultRow): Pair<String, Array<Item>> {
        val inventoryName = row[InventoriesTable.inventoryName]
        val itemIds = row[InventoriesTable.items]
        val amounts = row[InventoriesTable.amounts]

        val items = itemIds.zip(amounts).map { (itemId, amount) ->
            Item(itemId, amount)
        }.toTypedArray()

        return inventoryName to items
    }

    private fun loadOffers(playerId: Int): Array<ExchangeOffer> = offers(OffersTable.selectAll().where { OffersTable.playerId eq playerId }.toList())

    private fun offers(rows: List<ResultRow>): Array<ExchangeOffer> {
        val array = Array(6) { ExchangeOffer() }
        for (row in rows) {
            val id = row[OffersTable.id]
            val index = row[OffersTable.index]
            val item = row[OffersTable.item]
            val amount = row[OffersTable.amount]
            val price = row[OffersTable.price]
            val state = row[OffersTable.state]
            val completed = row[OffersTable.completed]
            val coins = row[OffersTable.coins]
            array[index] = ExchangeOffer(id = id, item = item, amount = amount, price = price, state = OfferState.valueOf(state), completed = completed, coins = coins)
        }
        return array
    }

    private fun loadHistory(playerId: Int): List<ExchangeHistory> = PlayerHistoryTable.selectAll().where { PlayerHistoryTable.playerId eq playerId }.map(::history)

    private fun history(row: ResultRow): ExchangeHistory {
        val item = row[PlayerHistoryTable.item]
        val amount = row[PlayerHistoryTable.amount]
        val coins = row[PlayerHistoryTable.coins]
        return ExchangeHistory(item, amount, coins)
    }

    private fun loadKills(playerId: Int): Map<String, Int> = KillsTable.selectAll().where { KillsTable.playerId eq playerId }.associate { row ->
        val category = row[KillsTable.category]
        val count = row[KillsTable.count]
        category to count
    }

    private fun loadRecords(playerId: Int): Map<String, Int> = RecordsTable.selectAll().where { RecordsTable.playerId eq playerId }.associate { row ->
        val type = row[RecordsTable.type]
        val millis = row[RecordsTable.millis]
        type to millis
    }

    private fun loadRecentEvents(playerId: Int): List<RecentEvent> = recentEvents(RecentEventsTable.selectAll().where { RecentEventsTable.playerId eq playerId }.toList())

    private fun recentEvents(rows: List<ResultRow>): List<RecentEvent> = rows
        .sortedBy { it[RecentEventsTable.index] }
        .map { row ->
            val time = row[RecentEventsTable.time]
            val title = row[RecentEventsTable.title]
            val description = row[RecentEventsTable.description]
            RecentEvent(time, title, description)
        }

    companion object {

        fun connect(username: String, password: String, driver: String, url: String, poolSize: Int) {
            val config = HikariConfig().apply {
                jdbcUrl = url
                driverClassName = driver
                this.username = username
                this.password = password
                maximumPoolSize = poolSize
                isReadOnly = false
                transactionIsolation = "TRANSACTION_SERIALIZABLE"
            }
            Database.connect(HikariDataSource(config))
            transaction {
                SchemaUtils.create(*tables, inBatch = true)
                // Drop the legacy grand_exchange_claims -> grand_exchange_offers foreign key.
                // Claims and offers are persisted by independent, uncoordinated save paths, so the
                // RESTRICT constraint blocked the per-player offer delete/reinsert. IF EXISTS keeps
                // this idempotent and a no-op on fresh databases.
                exec("ALTER TABLE grand_exchange_claims DROP CONSTRAINT IF EXISTS fk_grand_exchange_claims_offer_id__id")
                // Accounts registered from the client are named by email address, wider than the original 12 character usernames.
                exec("ALTER TABLE accounts ALTER COLUMN name TYPE VARCHAR(254)")
                exec("ALTER TABLE abuse_reports ALTER COLUMN reporter TYPE VARCHAR(254)")
            }
        }

        private const val UNIQUE_VIOLATION = "23505"

        internal val tables = arrayOf(AccountsTable, ExperienceTable, LevelsTable, VariablesTable, InventoriesTable, OffersTable, ActiveOffersTable, PlayerHistoryTable, ClaimsTable, ItemHistoryTable, ReportsTable, OffencesTable, KillsTable, RecordsTable, RecentEventsTable, WorldsTable, SessionsTable, NamesTable, LoginAttemptsTable, ExchangeLeaderTable, ExchangeRequestsTable, ExchangeFillsTable, ExchangeLimitsTable, ExchangePricesTable)

        private const val TYPE_STRING = 0.toByte()
        private const val TYPE_INT = 1.toByte()
        private const val TYPE_BOOLEAN = 2.toByte()
        private const val TYPE_DOUBLE = 3.toByte()
        private const val TYPE_LONG = 4.toByte()
        private const val TYPE_INT_LIST = 5.toByte()
        private const val TYPE_STRING_LIST = 6.toByte()
    }
}

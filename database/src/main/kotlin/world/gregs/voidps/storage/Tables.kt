package world.gregs.voidps.storage

import org.jetbrains.exposed.sql.Table

internal object AccountsTable : Table("accounts") {
    val id = integer("id").autoIncrement().uniqueIndex()
    val name = varchar("name", 254).uniqueIndex()
    val passwordHash = text("password_hash")
    val tile = integer("tile")
    val blockedSkills = array<Int>("blocked")
    val male = bool("male")
    val looks = array<Int>("looks")
    val colours = array<Int>("colours")
    val friends = array<String>("friends")
    val ranks = array<String>("ranks")
    val ignores = array<String>("ignores")

    override val primaryKey = PrimaryKey(id, name = "pk_account_id")
}

internal object ExperienceTable : Table("experience") {
    val playerId = integer("player_id").references(AccountsTable.id).uniqueIndex()
    val attack = integer("attack").default(0)
    val defence = integer("defence").default(0)
    val strength = integer("strength").default(0)
    val constitution = integer("constitution").default(0)
    val ranged = integer("ranged").default(0)
    val prayer = integer("prayer").default(0)
    val magic = integer("magic").default(0)
    val cooking = integer("cooking").default(0)
    val woodcutting = integer("woodcutting").default(0)
    val fletching = integer("fletching").default(0)
    val fishing = integer("fishing").default(0)
    val firemaking = integer("firemaking").default(0)
    val crafting = integer("crafting").default(0)
    val smithing = integer("smithing").default(0)
    val mining = integer("mining").default(0)
    val herblore = integer("herblore").default(0)
    val agility = integer("agility").default(0)
    val thieving = integer("thieving").default(0)
    val slayer = integer("slayer").default(0)
    val farming = integer("farming").default(0)
    val runecrafting = integer("runecrafting").default(0)
    val hunter = integer("hunter").default(0)
    val construction = integer("construction").default(0)
    val summoning = integer("summoning").default(0)
    val dungeoneering = integer("dungeoneering").default(0)
}

internal object LevelsTable : Table("levels") {
    val playerId = integer("player_id").references(AccountsTable.id).uniqueIndex()
    val attack = integer("attack").default(1)
    val defence = integer("defence").default(1)
    val strength = integer("strength").default(1)
    val constitution = integer("constitution").default(1)
    val ranged = integer("ranged").default(1)
    val prayer = integer("prayer").default(1)
    val magic = integer("magic").default(1)
    val cooking = integer("cooking").default(1)
    val woodcutting = integer("woodcutting").default(1)
    val fletching = integer("fletching").default(1)
    val fishing = integer("fishing").default(1)
    val firemaking = integer("firemaking").default(1)
    val crafting = integer("crafting").default(1)
    val smithing = integer("smithing").default(1)
    val mining = integer("mining").default(1)
    val herblore = integer("herblore").default(1)
    val agility = integer("agility").default(1)
    val thieving = integer("thieving").default(1)
    val slayer = integer("slayer").default(1)
    val farming = integer("farming").default(1)
    val runecrafting = integer("runecrafting").default(1)
    val hunter = integer("hunter").default(1)
    val construction = integer("construction").default(1)
    val summoning = integer("summoning").default(1)
    val dungeoneering = integer("dungeoneering").default(1)
}

internal object VariablesTable : Table("variables") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val name = text("name")
    val type = byte("type")
    val string = text("string_value").nullable().default(null)
    val int = integer("int_value").nullable().default(null)
    val boolean = bool("boolean_value").nullable().default(null)
    val double = double("double_value").nullable().default(null)
    val long = long("long_value").nullable().default(null)
    val stringList = array<String>("string_list_value").nullable().default(null)
    val intList = array<Int>("int_list_value").nullable().default(null)

    init {
        index(true, playerId, name)
    }
}

internal object InventoriesTable : Table("inventories") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val inventoryName = text("inventory_name")
    val items = array<String>("items")
    val amounts = array<Int>("amounts")

    init {
        index(true, playerId, inventoryName)
    }
}

internal object OffersTable : Table("grand_exchange_offers") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val id = integer("id")
    val index = integer("index")
    val item = text("item")
    val amount = integer("amount")
    val price = integer("price")
    val state = text("state")
    val completed = integer("completed").default(0)
    val lastActive = long("last_active").default(0)
    val coins = integer("coins").default(0)

    init {
        index(true, playerId, index, id)
    }

    override val primaryKey = PrimaryKey(id, name = "pk_offer_id")
}

internal object ActiveOffersTable : Table("grand_exchange_active_offers") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val id = integer("id")
    val item = text("item")
    val remaining = integer("remaining")
    val price = integer("price")
    val coins = integer("coins").default(0)
    val lastActive = long("last_active").default(0)
    val sell = bool("sell").default(true)

    init {
        index(true, playerId, id)
    }

    override val primaryKey = PrimaryKey(OffersTable.id, name = "pk_active_offer_id")
}

internal object PlayerHistoryTable : Table("player_exchange_history") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val index = integer("index")
    val item = text("item")
    val amount = integer("amount")
    val coins = integer("coins")
    init {
        index(true, playerId, index)
    }
}

internal object ClaimsTable : Table("grand_exchange_claims") {
    // Logically references OffersTable.id, but without a foreign key constraint: claims and offers
    // are saved by independent paths, so enforcement would block the per-player offer delete/reinsert.
    val offerId = integer("offer_id").uniqueIndex()
    val amount = integer("amount")
    val coins = integer("coins")
}

internal object ReportsTable : Table("abuse_reports") {
    val id = integer("id").autoIncrement().uniqueIndex()
    val reporter = varchar("reporter", 254)
    val reported = text("reported")
    val rule = integer("rule")
    val ruleName = text("rule_name")
    val mute = bool("mute")
    val suggestion = text("suggestion")
    val time = integer("time")
    val evidence = array<String>("evidence")

    override val primaryKey = PrimaryKey(id, name = "pk_report_id")
}

internal object OffencesTable : Table("offences") {
    val id = integer("id").autoIncrement().uniqueIndex()
    val playerId = integer("player_id").references(AccountsTable.id).index()
    val moderator = varchar("moderator", 254)
    val type = text("type")
    val rule = integer("rule")
    val ruleName = text("rule_name")
    val issued = integer("issued")
    val expires = integer("expires")
    val blackMark = text("black_mark").nullable().default(null)
    val evidence = array<String>("evidence")
    val lifted = integer("lifted").nullable().default(null)

    override val primaryKey = PrimaryKey(id, name = "pk_offence_id")
}

internal object ItemHistoryTable : Table("grand_exchange_item_history") {
    val item = text("item")
    val timestamp = long("timestamp")
    val timeframe = text("timeframe")
    val open = integer("open")
    val high = integer("high")
    val low = integer("low")
    val close = integer("close")
    val volume = long("volume")
    val count = integer("count")
    val averageHigh = double("average_high")
    val averageLow = double("average_low")
    val volumeHigh = long("volume_high")
    val volumeLow = long("volume_low")
}

internal object KillsTable : Table("kills") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val category = text("category")
    val count = integer("count")
    init {
        index(true, playerId, category)
    }
}

internal object RecordsTable : Table("timed_records") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val type = text("type")
    val millis = integer("millis")
    init {
        index(true, playerId, type)
    }
}

internal object RecentEventsTable : Table("recent_events") {
    val playerId = integer("player_id").references(AccountsTable.id)
    val index = integer("index")
    val time = integer("time")
    val title = text("title")
    val description = text("description")
    init {
        index(true, playerId, index)
    }
}

/**
 * Worlds sharing accounts through this database
 */
internal object WorldsTable : Table("shared_worlds") {
    val id = integer("id")
    val flags = integer("flags")
    val activity = text("activity")
    val address = text("address")
    val players = integer("players")
    val country = integer("country")
    val location = text("location")
    val heartbeat = long("heartbeat")
    val settings = text("settings")

    override val primaryKey = PrimaryKey(id, name = "pk_shared_world_id")
}

/**
 * Which world each account in use is on
 */
internal object SessionsTable : Table("shared_world_sessions") {
    val account = varchar("account", 254)
    val world = integer("world")
    val leaving = bool("leaving").default(false)
    val since = long("since")

    // Empty until they've entered the lobby or world
    val variables = array<String>("variables").default(emptyList())
    val lobby = bool("lobby").default(false)
    val friends = array<String>("friends").default(emptyList())
    val ranks = array<String>("ranks").default(emptyList())
    val ignores = array<String>("ignores").default(emptyList())
    val channel = varchar("channel", 254).default("")

    override val primaryKey = PrimaryKey(account, name = "pk_shared_world_session")
}

/**
 * Display names given out recently, which might not have been saved with their accounts yet
 */
internal object NamesTable : Table("shared_world_names") {
    val name = varchar("name", 254)
    val account = varchar("account", 254)
    val since = long("since")

    override val primaryKey = PrimaryKey(name, name = "pk_shared_world_name")
}

internal object LoginAttemptsTable : Table("shared_world_login_attempts") {
    val key = varchar("key", 300)
    val count = integer("count")
    val start = long("start")

    override val primaryKey = PrimaryKey(key, name = "pk_shared_world_login_attempt")
}

/**
 * The world matching the grand exchange offers of every world
 */
internal object ExchangeLeaderTable : Table("shared_exchange_leader") {
    val id = integer("id")
    val world = integer("world")
    val term = integer("term")

    override val primaryKey = PrimaryKey(id, name = "pk_shared_exchange_leader")
}

/**
 * Offers made and cancelled, kept once [handled] so an offer can't be made twice
 */
internal object ExchangeRequestsTable : Table("shared_exchange_requests") {
    val number = integer("number").autoIncrement()
    val offer = integer("offer")
    val cancel = bool("cancel")
    val sell = bool("sell")
    val account = varchar("account", 254)
    val item = text("item")
    val amount = integer("amount")
    val price = integer("price")
    val timestamp = long("timestamp")
    val handled = bool("handled").default(false).index()

    init {
        uniqueIndex(offer, cancel)
    }

    override val primaryKey = PrimaryKey(number, name = "pk_shared_exchange_request")
}

/**
 * What came of each offer, removed after the player has been saved with it
 */
internal object ExchangeFillsTable : Table("shared_exchange_fills") {
    val number = integer("number").autoIncrement()
    val offer = integer("offer")
    val account = varchar("account", 254).index()
    val amount = integer("amount")
    val price = integer("price")
    val cancelled = bool("cancelled").default(false)

    override val primaryKey = PrimaryKey(number, name = "pk_shared_exchange_fill")
}

internal object ExchangeLimitsTable : Table("shared_exchange_limits") {
    val account = varchar("account", 254)
    val item = varchar("item", 254)
    val amount = integer("amount")
    val timestamp = long("timestamp")

    override val primaryKey = PrimaryKey(account, item, name = "pk_shared_exchange_limit")
}

internal object ExchangePricesTable : Table("shared_exchange_prices") {
    val item = varchar("item", 254)
    val price = integer("price")

    override val primaryKey = PrimaryKey(item, name = "pk_shared_exchange_price")
}

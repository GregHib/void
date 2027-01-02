package world.gregs.voidps.engine.entity.character.player

import world.gregs.voidps.engine.data.SharedPlayer

/**
 * Stand-ins for the players using other worlds, so they can be befriended, messaged and share friends chats like anyone
 * else. What's sent to their client is passed on to the world they're using. Should only be accessed from the game thread.
 */
object RemotePlayers : Iterable<Player> {
    private val players = LinkedHashMap<String, Player>()
    private val shared = HashMap<String, SharedPlayer>()

    fun add(player: Player) {
        player.index = Lobby.nextIndex()
        players[player.accountName.lowercase()] = player
    }

    fun update(player: SharedPlayer) {
        shared[player.account.lowercase()] = player
    }

    fun remove(account: String): Player? {
        shared.remove(account.lowercase())
        return players.remove(account.lowercase())
    }

    fun findByAccount(account: String): Player? = players[account.lowercase()]

    fun find(name: String): Player? {
        val displayName = name.replace('_', ' ')
        return players.values.firstOrNull { it.name.equals(displayName, ignoreCase = true) }
    }

    fun shared(player: Player): SharedPlayer? = if (contains(player)) shared[player.accountName.lowercase()] else null

    operator fun contains(player: Player) = players[player.accountName.lowercase()] === player

    fun clear() {
        players.clear()
        shared.clear()
    }

    override fun iterator(): Iterator<Player> = players.values.iterator()
}

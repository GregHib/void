package world.gregs.voidps.engine.entity.character.player

import world.gregs.voidps.engine.data.Settings

/**
 * Players logged in to the lobby, who can use friends, private messages and friends chat without being in the world.
 * They're never in [Players], and should only be accessed from the game thread.
 */
object Lobby : Iterable<Player> {
    // TODO how the lobby is listed for friends in 2011 is unsourced; the id only has to differ from every world's
    private const val WORLD_ID = 1100
    private const val WORLD_NAME = "Lobby"

    private val players = mutableListOf<Player>()

    /**
     * Players are compared by index so everyone in the lobby needs one no world player has; -1 is the default.
     */
    private var indexer = -2

    fun add(player: Player) {
        player.index = indexer--
        players.add(player)
    }

    fun remove(player: Player): Boolean = players.remove(player)

    fun find(name: String): Player? {
        val displayName = name.replace('_', ' ')
        return players.firstOrNull { it.name.equals(displayName, ignoreCase = true) }
    }

    fun findByAccount(name: String): Player? = players.firstOrNull { it.accountName == name }

    fun clear() = players.clear()

    /**
     * World id shown to others for [player]
     */
    fun worldId(player: Player): Int = if (player in players) WORLD_ID else Settings.world

    fun worldName(player: Player): String = if (player in players) WORLD_NAME else Settings.worldName

    override fun iterator(): Iterator<Player> = players.iterator()
}

package world.gregs.voidps.engine.entity.character.player

import world.gregs.voidps.engine.data.Settings
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Players logged in to the lobby, who can use friends, private messages and friends chat without being in the world.
 * They're never in [Players], and should only be accessed from the game thread.
 */
object Lobby : Iterable<Player> {
    /**
     * How the lobby of [world] is listed for friends, its id only has to differ from every world's
     */
    fun worldId(world: Int = Settings.world) = 1100 + world

    fun worldName(world: Int = Settings.world) = "Lobby $world"

    // Also read by the thread stopping the server
    private val players = CopyOnWriteArrayList<Player>()

    /**
     * Players are compared by index so everyone outside of the world needs one no world player has; -1 is the default.
     */
    private var indexer = -2

    fun add(player: Player) {
        player.index = nextIndex()
        players.add(player)
    }

    internal fun nextIndex(): Int = indexer--

    fun remove(player: Player): Boolean = players.remove(player)

    fun find(name: String): Player? {
        val displayName = name.replace('_', ' ')
        return players.firstOrNull { it.name.equals(displayName, ignoreCase = true) }
    }

    fun findByAccount(name: String): Player? = players.firstOrNull { it.accountName == name }

    fun clear() = players.clear()

    override fun iterator(): Iterator<Player> = players.iterator()
}

package world.gregs.voidps.engine.entity.character.player

import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.MAX_PLAYERS
import world.gregs.voidps.engine.entity.character.CharacterIndexMap
import world.gregs.voidps.engine.entity.character.CharacterSearch
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.Zone

object Players : Iterable<Player>, CharacterSearch<Player> {
    private val players = mutableListOf<Player>()
    private val indexArray: Array<Player?> = arrayOfNulls(MAX_PLAYERS)
    private var indexer = 1
    private val map = CharacterIndexMap(MAX_PLAYERS)
    val size: Int
        get() = players.size

    /**
     * Finds a player by display name, or a bot if no player has it as they can have the same one
     */
    fun find(name: String): Player? {
        val displayName = name.replace('_', ' ')
        var bot: Player? = null
        for (player in players) {
            if (!player.name.equals(displayName, ignoreCase = true)) {
                continue
            }
            if (!player.contains("bot")) {
                return player
            }
            bot = bot ?: player
        }
        return bot
    }

    fun findByAccount(name: String): Player? = firstOrNull { it.accountName == name }

    fun add(player: Player): Boolean {
        if (player.index == -1 || indexArray[player.index] != null) {
            return false
        }
        map.add(player.tile.zone.id, player.index)
        indexArray[player.index] = player
        return players.add(player)
    }

    fun update(player: Player, from: Tile) {
        if (player.tile.zone != from.zone) {
            map.add(player.tile.zone.id, player.index)
        }
    }

    fun remove(player: Player): Boolean {
        indexArray[player.index] = null
        map.remove(player.tile.zone.id, player.index)
        return players.remove(player)
    }

    internal fun index(): Int? {
        if (indexer < indexArray.size) {
            return indexer++
        }
        for (i in 1 until indexArray.size) {
            if (indexArray[i] == null) {
                return i
            }
        }
        return null
    }

    fun indexed(index: Int): Player? = indexArray.getOrNull(index)

    /**
     * Calls [action] for every player on the same level within [radius] tiles of [tile], searching only nearby zones
     */
    fun forEachNear(tile: Tile, radius: Int, action: (Player) -> Unit) {
        val minX = (tile.x - radius).coerceAtLeast(0) shr 3
        val minY = (tile.y - radius).coerceAtLeast(0) shr 3
        val maxX = (tile.x + radius) shr 3
        val maxY = (tile.y + radius) shr 3
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                map.onEach(Zone(x, y, tile.level).id) { index ->
                    val player = indexed(index) ?: return@onEach
                    if (player.tile.within(tile, radius)) {
                        action(player)
                    }
                }
            }
        }
    }

    override fun at(tile: Tile): List<Player> {
        val list = mutableListOf<Player>()
        map.onEach(tile.zone.id) { index ->
            val player = indexed(index) ?: return@onEach
            if (player.tile == tile) {
                list.add(player)
            }
        }
        return list
    }

    override fun at(zone: Zone): List<Player> {
        val list = mutableListOf<Player>()
        map.onEach(zone.id) { index ->
            list.add(indexed(index) ?: return@onEach)
        }
        return list
    }

    /**
     * Non-allocating chebyshev-radius scan centred on [center]. Iterates only the zones whose
     * bounds overlap `[center.x ± radius]` × `[center.y ± radius]` on [center]'s level, then
     * filters each zone's players by exact tile bounds.
     *
     * Dramatically cheaper than calling [at] per-tile in a spiral: one zone lookup per overlapping
     * zone (≤ 25 for radius 15) versus 961 tile lookups each scanning the full zone.
     */
    fun forEachInRadius(center: Tile, radius: Int, action: (Player) -> Unit) {
        val minZx = (center.x - radius) shr 3
        val maxZx = (center.x + radius) shr 3
        val minZy = (center.y - radius) shr 3
        val maxZy = (center.y + radius) shr 3
        val level = center.level
        for (zx in minZx..maxZx) {
            for (zy in minZy..maxZy) {
                map.onEach(Zone.id(zx, zy, level)) { index ->
                    val player = indexArray[index] ?: return@onEach
                    val dx = player.tile.x - center.x
                    if (dx < -radius || dx > radius) return@onEach
                    val dy = player.tile.y - center.y
                    if (dy < -radius || dy > radius) return@onEach
                    action(player)
                }
            }
        }
    }

    fun clear() {
        for (player in this) {
            Despawn.player(player)
        }
        indexArray.fill(null)
        players.clear()
        indexer = 1
        map.clear()
    }

    fun shuffle() = players.shuffle()

    override fun iterator(): Iterator<Player> = players.iterator()
}

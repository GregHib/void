package content.bot.behaviour.navigation

import org.rsmod.game.pathfinder.collision.CollisionFlagMap
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.type.Tile

/**
 * Breadth first search outwards from a tile, visiting every tile which can be walked to.
 * Moves between tiles exactly as [org.rsmod.game.pathfinder.PathFinder] does and covers the same area, so any tile visited can also be walked to.
 *
 * Reuses its arrays between searches so isn't thread safe.
 */
class NodeSearch(private val collisions: CollisionFlagMap) {

    fun interface Visitor {
        fun visit(tile: Int, distance: Int)
    }

    private val queue = IntArray(SIZE * SIZE)
    private val distances = IntArray(SIZE * SIZE)

    /**
     * The [search] each tile was last queued in, saves clearing between searches
     */
    private val visited = IntArray(SIZE * SIZE)
    private var search = 0
    private var tail = 0

    /**
     * Calls [visitor] with the id and number of steps to each tile within [limit] steps of [start], closest first.
     */
    fun search(start: Tile, limit: Int = Int.MAX_VALUE, visitor: Visitor) {
        search++
        tail = 0
        val level = start.level
        val baseX = start.x - SIZE / 2
        val baseY = start.y - SIZE / 2
        enqueue(SIZE / 2, SIZE / 2, 0)
        var head = 0
        while (head < tail) {
            val index = queue[head++]
            val localX = index / SIZE
            val localY = index % SIZE
            val x = baseX + localX
            val y = baseY + localY
            val distance = distances[index]
            visitor.visit(Tile.id(x, y, level), distance)
            if (distance >= limit) {
                continue
            }
            val next = distance + 1
            val west = localX > 0 && open(x - 1, y, level, CollisionFlag.BLOCK_WEST_ROUTE_BLOCKER)
            val east = localX < SIZE - 1 && open(x + 1, y, level, CollisionFlag.BLOCK_EAST_ROUTE_BLOCKER)
            val south = localY > 0 && open(x, y - 1, level, CollisionFlag.BLOCK_SOUTH_ROUTE_BLOCKER)
            val north = localY < SIZE - 1 && open(x, y + 1, level, CollisionFlag.BLOCK_NORTH_ROUTE_BLOCKER)
            if (west) {
                enqueue(localX - 1, localY, next)
            }
            if (east) {
                enqueue(localX + 1, localY, next)
            }
            if (south) {
                enqueue(localX, localY - 1, next)
            }
            if (north) {
                enqueue(localX, localY + 1, next)
            }
            // Diagonal steps also need both of the tiles beside them to be open
            if (south && west && open(x - 1, y - 1, level, CollisionFlag.BLOCK_SOUTH_WEST_ROUTE_BLOCKER)) {
                enqueue(localX - 1, localY - 1, next)
            }
            if (south && east && open(x + 1, y - 1, level, CollisionFlag.BLOCK_SOUTH_EAST_ROUTE_BLOCKER)) {
                enqueue(localX + 1, localY - 1, next)
            }
            if (north && west && open(x - 1, y + 1, level, CollisionFlag.BLOCK_NORTH_WEST_ROUTE_BLOCKER)) {
                enqueue(localX - 1, localY + 1, next)
            }
            if (north && east && open(x + 1, y + 1, level, CollisionFlag.BLOCK_NORTH_EAST_ROUTE_BLOCKER)) {
                enqueue(localX + 1, localY + 1, next)
            }
        }
    }

    private fun open(x: Int, y: Int, level: Int, flag: Int) = collisions[x, y, level] and flag == 0

    private fun enqueue(localX: Int, localY: Int, distance: Int) {
        val index = localX * SIZE + localY
        if (visited[index] == search) {
            return
        }
        visited[index] = search
        distances[index] = distance
        queue[tail++] = index
    }

    private companion object {
        /**
         * Width of the area searched, the same as the path finder's
         */
        const val SIZE = 128
    }
}

package content.bot.behaviour.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.PathFinder
import org.rsmod.game.pathfinder.collision.CollisionFlagMap
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.type.Tile
import kotlin.random.Random

class NodeSearchTest {

    private val collisions = CollisionFlagMap()
    private val search = NodeSearch(collisions)
    private val start = Tile(3210, 3210)

    @Test
    fun `Open tiles cost the number of steps to them`() {
        allocate(3200, 3200, 24)

        val found = search()

        assertEquals(24 * 24, found.size)
        assertEquals(0, found[start])
        assertEquals(5, found[start.add(5, 0)])
        assertEquals(5, found[start.add(5, -3)])
    }

    @Test
    fun `Tiles past the limit aren't visited`() {
        allocate(3200, 3200, 24)

        val found = search(limit = 3)

        assertEquals(7 * 7, found.size)
        assertEquals(3, found.values.max())
    }

    @Test
    fun `Tiles on another level aren't visited`() {
        allocate(3200, 3200, 24)
        allocate(3200, 3200, 24, level = 1)

        assertFalse(search().keys.any { it.level != 0 })
    }

    @Test
    fun `Tiles behind a wall aren't visited`() {
        allocate(3200, 3200, 24)
        wall(3212, 3200..3223)

        val found = search()

        assertEquals(12 * 24, found.size)
        assertFalse(found.containsKey(start.add(3, 0)))
    }

    @Test
    fun `Tiles behind a wall cost the walk around it`() {
        allocate(3200, 3200, 24)
        wall(3212, 3200..3219)

        // 10 steps up to the gap at y 3220, 1 through it and 10 back down
        assertEquals(21, search()[start.add(3, 0)])
    }

    @Test
    fun `Corners can't be cut`() {
        allocate(3200, 3200, 24)
        collisions.add(start.x + 1, start.y, 0, CollisionFlag.OBJECT_ROUTE_BLOCKER)

        // Around the object rather than straight past its corner
        assertEquals(2, search()[start.add(1, 1)])
    }

    @Test
    fun `Searches don't affect each other`() {
        allocate(3200, 3200, 24)
        val expected = search()
        search.search(Tile(3202, 3222), 4) { _, _ -> }

        assertEquals(expected, search())
    }

    @Test
    fun `Finds the same tiles as the path finder`() {
        val pathFinder = PathFinder(collisions, useRouteBlockerFlags = true)
        val flags = intArrayOf(
            CollisionFlag.OBJECT_ROUTE_BLOCKER,
            CollisionFlag.WALL_NORTH_ROUTE_BLOCKER,
            CollisionFlag.WALL_EAST_ROUTE_BLOCKER,
            CollisionFlag.WALL_SOUTH_ROUTE_BLOCKER,
            CollisionFlag.WALL_WEST_ROUTE_BLOCKER,
            CollisionFlag.WALL_NORTH_EAST_ROUTE_BLOCKER,
            CollisionFlag.WALL_SOUTH_WEST_ROUTE_BLOCKER,
        )
        for (seed in 0 until 20) {
            val random = Random(seed)
            allocate(3200, 3200, 24)
            for (x in 3200 until 3224) {
                for (y in 3200 until 3224) {
                    collisions[x, y, 0] = if (random.nextInt(100) < 45) flags.random(random) else 0
                }
            }
            val found = search()
            for (x in 3200 until 3224) {
                for (y in 3200 until 3224) {
                    val route = pathFinder.findPath(0, start.x, start.y, x, y)
                    val reached = route.success && !route.alternative
                    assertEquals(reached, found.containsKey(Tile(x, y)), "seed=$seed x=$x y=$y")
                }
            }
        }
    }

    private fun search(limit: Int = Int.MAX_VALUE): Map<Tile, Int> = buildMap {
        search.search(start, limit) { tile, distance -> put(Tile(tile), distance) }
    }

    private fun allocate(minX: Int, minY: Int, size: Int, level: Int = 0) {
        for (x in minX until minX + size step 8) {
            for (y in minY until minY + size step 8) {
                collisions.allocateIfAbsent(x, y, level)
            }
        }
    }

    /**
     * Adds a wall on the west side of [x]
     */
    private fun wall(x: Int, range: IntRange) {
        for (y in range) {
            collisions.add(x, y, 0, CollisionFlag.WALL_WEST_ROUTE_BLOCKER)
            collisions.add(x - 1, y, 0, CollisionFlag.WALL_EAST_ROUTE_BLOCKER)
        }
    }
}

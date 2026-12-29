package content.area.wilderness

import WorldTest
import content.bot.behaviour.NavigationGraphLoader
import content.bot.behaviour.action.BotWalkTo
import content.bot.behaviour.navigation.NavigationGraph.Node
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.PathFinder
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.move.findPath
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile

class WildernessNavigationTest : WorldTest() {

    private val wilderness = { tile: Tile -> tile.level == 0 && tile.x in 2944..3391 && tile.y in 3464..3967 }

    @Test
    fun `Every walk between two places in the wilderness is possible`() {
        val graph = NavigationGraphLoader.graph
        val pathFinder = get<PathFinder>()
        val broken = mutableListOf<String>()
        var walks = 0
        for (node in 1 until graph.nodeCount) {
            val from = graph.tile(node)
            if (!wilderness(from) || from.y < 3520) {
                continue
            }
            for (edge in graph.edges(node) ?: continue) {
                val walk = graph.actions(edge)?.singleOrNull() as? BotWalkTo ?: continue
                walks++
                val route = pathFinder.findPath(0, from.x, from.y, walk.x, walk.y)
                if (!route.success || route.alternative) {
                    broken.add("$from to ${walk.x}, ${walk.y}")
                }
            }
        }
        assertTrue(walks > 5000) { "Only $walks walks found" }
        assertTrue(broken.isEmpty()) { "Can't walk $broken" }
    }

    @Test
    fun `Everywhere in the wilderness can be reached from Edgeville and left again`() {
        val graph = NavigationGraphLoader.graph
        val nodes = (1 until graph.nodeCount).filter { wilderness(graph.tile(it)) && graph.tile(it).y > 3520 }
        val bank = (1 until graph.nodeCount).first { graph.tile(it) in Areas["edgeville_bank"] }
        val leaving = Array(graph.nodeCount) { node -> graph.edges(node)?.map { graph.endTile(it) }.orEmpty() }
        val index = (0 until graph.nodeCount).associateBy { graph.tile(it) }
        val entering = Array(graph.nodeCount) { mutableListOf<Tile>() }
        for ((node, ends) in leaving.withIndex()) {
            for (end in ends) {
                entering[index.getValue(end)].add(graph.tile(node))
            }
        }
        for (edges in listOf(leaving, entering)) {
            val reached = mutableSetOf(bank)
            val queue = ArrayDeque(reached)
            while (queue.isNotEmpty()) {
                for (tile in edges[queue.removeFirst()]) {
                    val node = index.getValue(tile)
                    // The Edgeville lever only goes one way
                    if (node != 0 && reached.add(node)) {
                        queue.add(node)
                    }
                }
            }
            assertTrue(nodes.size > 900)
            assertTrue(nodes.all { it in reached }) { "Can't get to ${nodes.filter { it !in reached }.map { graph.tile(it) }}" }
        }
    }

    @Test
    fun `Routes between places south of the wall don't cut through the wilderness`() {
        val graph = NavigationGraphLoader.graph
        val player = createPlayer(Tile(3093, 3493))
        val south = (1 until graph.nodeCount).filter { graph.tile(it).run { level == 0 && x in 2944..3391 && y in 3380..3520 } }
        val shortcuts = mutableListOf<String>()
        val route = mutableListOf<Int>()
        for (start in south) {
            for (end in south) {
                if (start != end && graph.find(player, route, Node(start, 0), end) && route.any { graph.endTile(it).run { level == 0 && y in 3521..3967 } }) {
                    shortcuts.add("${graph.tile(start)} to ${graph.tile(end)}")
                }
            }
        }
        assertTrue(shortcuts.isEmpty()) { "${shortcuts.size} of ${south.size} squared: ${shortcuts.take(10)}" }
    }
}

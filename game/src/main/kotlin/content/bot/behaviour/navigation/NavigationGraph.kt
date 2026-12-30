package content.bot.behaviour.navigation

import content.bot.behaviour.action.ActionParser
import content.bot.behaviour.action.BotAction
import content.bot.behaviour.action.BotWalkTo
import content.bot.behaviour.actions
import content.bot.behaviour.condition.Condition
import content.bot.behaviour.requirements
import content.bot.bot
import content.bot.isBot
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap
import world.gregs.config.Config
import world.gregs.config.ConfigReader
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Distance
import world.gregs.voidps.type.Tile
import java.util.PriorityQueue

/**
 * Weighted navigation graph for bot pathfinding.
 * Represents a directed graph of nodes and edges with:
 *  - Per-edge weights, actions, and traversal conditions.
 *  - Optional shortcuts (e.g. teleports) treated as virtual edges.
 *  - Node metadata such as tiles and area tags.
 */
class NavigationGraph(
    private val startNodes: IntArray = intArrayOf(),
    private val endNodes: IntArray = intArrayOf(),
    private val edgeWeights: IntArray = intArrayOf(),
    private val edgeConditions: Array<List<Condition>?> = emptyArray(),
    private val actions: Array<List<BotAction>?> = emptyArray(),
    private val adjacentEdges: Array<IntArray?> = emptyArray(),
    private val tiles: IntArray = intArrayOf(),
    private val tags: Array<Set<String>?> = emptyArray(),
    private val shortcuts: Map<Int, NavigationShortcut> = emptyMap(),
    var nodeCount: Int = 0,
) {

    /**
     * Nodes by tile id, 0 (the virtual node) for tiles without one
     */
    private val nodes = Int2IntOpenHashMap(tiles.size)

    init {
        for (index in 1 until tiles.size) {
            nodes.put(tiles[index], index)
        }
    }

    fun shortcut(edge: Int) = shortcuts[edge]

    fun actions(edge: Int): List<BotAction>? = actions[edge]

    fun weight(edge: Int): Int = edgeWeights[edge]

    fun edges(node: Int): IntArray? = adjacentEdges[node]

    fun tile(node: Int): Tile = Tile(tiles[node])

    /**
     * Tile [edge] is travelled from, null for shortcuts as they can be used anywhere
     */
    fun startTile(edge: Int): Tile? {
        val node = startNodes[edge]
        return if (node == 0) null else Tile(tiles[node])
    }

    fun endTile(edge: Int): Tile {
        val nodeIndex = endNodes[edge]
        return Tile(tiles[nodeIndex])
    }

    /**
     * Find a path to the nearest area with a [tag].
     */
    fun findNearest(player: Player, output: MutableList<Int>, tag: String, search: NodeSearch): Boolean = find(player, output, search) {
        tags[it]?.contains(tag) ?: false
    }

    /**
     * Find a path to [area].
     */
    fun find(player: Player, output: MutableList<Int>, area: String, search: NodeSearch): Boolean = find(player, output, search) {
        Tile(tiles[it]) in Areas[area]
    }

    /**
     * Only looks for starting points further away when there's no route from those nearby, as it's a much larger [search]
     */
    private fun find(player: Player, output: MutableList<Int>, search: NodeSearch, target: (Int) -> Boolean): Boolean = find(player, output, startingPoints(player, search, NEARBY_STEPS), target) ||
        find(player, output, startingPoints(player, search), target)

    /**
     * Nodes [player] can walk to within [limit] steps costing the number of steps to them, plus any usable shortcuts.
     */
    internal fun startingPoints(player: Player, search: NodeSearch, limit: Int = Int.MAX_VALUE): Set<Node> = buildSet {
        search.search(player.tile, limit) { tile, distance ->
            val node = nodes.get(tile)
            if (node != 0) {
                add(Node(node, distance))
            }
        }
        // Check for shortcuts (i.e. item teleports)
        val blocked = if (player.isBot) player.bot.blocked else emptySet()
        for (shortcut in shortcuts.values) {
            if (blocked.contains(shortcut.id)) {
                continue
            }
            if (shortcut.requires.any { !it.check(player) }) {
                continue
            }
            add(Node(0, 0))
            break
        }
    }

    internal fun find(player: Player, output: MutableList<Int>, start: Node, target: Int) = find(player, output, setOf(start)) { it == target }

    internal fun find(player: Player, output: MutableList<Int>, start: Set<Node>, target: Int) = find(player, output, start) { it == target }

    internal fun find(player: Player, output: MutableList<Int>, start: Node, target: (Int) -> Boolean) = find(player, output, setOf(start), target)

    /**
     * Dijkstra algorithm
     * Searches from a virtual starting node traverses all [adjacentEdges] until a [target] is found.
     * Appends the completed route of edge indices to [output].
     * @return successful route found.
     */
    internal fun find(player: Player, output: MutableList<Int>, startingPoints: Set<Node>, target: (Int) -> Boolean): Boolean {
        output.clear()
        val queue = PriorityQueue<Node>()
        val visited = BooleanArray(nodeCount)
        val distance = IntArray(nodeCount) { Int.MAX_VALUE }
        val parentNode = IntArray(nodeCount) { -1 }
        val previousEdge = IntArray(nodeCount) { -1 }

        for (start in startingPoints) {
            if (target(start.index)) {
                // Don't select target starting points, otherwise we'll have no edges to traverse.
                // Not an issue as we queue all nearby points - normal dijkstra's would produce points not edges.
                continue
            }
            distance[start.index] = start.cost
            queue.add(start)
        }
        while (queue.isNotEmpty()) {
            val (node, cost) = queue.poll()
            if (target(node)) {
                // Reconstruct the path
                var previous = node
                while (parentNode[previous] != -1) {
                    output.add(0, previousEdge[previous])
                    previous = parentNode[previous]
                }
                return true
            }
            if (visited[node]) {
                continue
            }
            visited[node] = true
            for (edge in adjacentEdges[node] ?: continue) {
                val to = endNodes[edge]
                if (visited[to]) {
                    continue
                }
                val weight = edgeWeights[edge]
                if (cost + weight >= distance[to]) {
                    continue
                }
                val conditions = edgeConditions[edge]
                if (conditions != null && conditions.any { !it.check(player) }) {
                    continue
                }
                distance[to] = cost + weight
                parentNode[to] = node
                previousEdge[to] = edge
                queue.add(Node(to, cost + weight))
            }
        }
        return false
    }

    internal data class Node(val index: Int, val cost: Int = 0) : Comparable<Node> {
        override fun compareTo(other: Node) = cost.compareTo(other.cost)
    }

    internal class Builder {
        // Nodes
        val tiles = LinkedHashSet<Tile>()
        val nodes = mutableSetOf<Int>()
        val tags = mutableListOf<Set<String>?>()

        // Edges
        val startNodes = mutableListOf<Int>()
        val endNodes = mutableListOf<Int>()
        val weights = mutableListOf<Int>()
        val conditions = mutableListOf<List<Condition>?>()
        val actions = mutableListOf<List<BotAction>?>()
        val edges = mutableMapOf<Int, MutableList<Int>>()
        var edgeCount = 0

        val shortcuts = mutableMapOf<Int, NavigationShortcut>()

        init {
            tiles.add(Tile.EMPTY) // Virtual
            tags.add(null)
            nodes.add(0)
        }

        fun add(shortcut: NavigationShortcut): Int {
            val name = shortcut.produces.firstOrNull { it.startsWith("area:") }?.removePrefix("area:") ?: throw IllegalArgumentException("Shortcut requires location product ${shortcut.id}")
            val area = Areas[name]
            val end = tiles.indexOfFirst { it in area }
            if (end == -1) {
                throw IllegalArgumentException("Unable to find nav graph tile in shortcut area '$name'.")
            }
            val index = addEdge(0, end, shortcut.weight, shortcut.actions, shortcut.requires)
            shortcuts[index] = shortcut
            return index
        }

        fun addBiEdge(from: Tile, to: Tile, weight: Int, actions: List<BotAction>) {
            val start = add(from)
            val end = add(to)
            addEdge(start, end, weight, actions)
            addEdge(end, start, weight, actions)
        }

        fun addEdge(from: Tile, to: Tile, weight: Int, actions: List<BotAction>, conditions: List<Condition>?) {
            val start = add(from)
            val end = add(to)
            addEdge(start, end, weight, actions, conditions)
        }

        fun add(tile: Tile): Int {
            if (tiles.add(tile)) {
                val tags = Areas.get(tile.zone).filter { it.area.contains(tile) }.flatMap { it.tags }
                this.tags.add(if (tags.isNotEmpty()) tags.toSet() else null)
                return tiles.size - 1
            }
            return tiles.indexOf(tile)
        }

        fun addEdge(start: Int, end: Int, weight: Int, actions: List<BotAction>? = null, conditions: List<Condition>? = null): Int {
            val edgeIndex = edgeCount++
            nodes.add(start)
            nodes.add(end)
            edges.getOrPut(start) { mutableListOf() }.add(edgeIndex)
            weights.add(weight)
            startNodes.add(start)
            endNodes.add(end)
            this.conditions.add(conditions)
            this.actions.add(actions)
            return edgeIndex
        }

        fun build() = NavigationGraph(
            startNodes = startNodes.toIntArray(),
            endNodes = endNodes.toIntArray(),
            edgeWeights = weights.toIntArray(),
            edgeConditions = conditions.toTypedArray(),
            actions = actions.toTypedArray(),
            adjacentEdges = Array(nodes.size) { edges[it]?.toIntArray() },
            nodeCount = nodes.size,
            tiles = tiles.map { it.id }.toIntArray(),
            tags = tags.toTypedArray(),
            shortcuts = shortcuts,
        )

        fun print() {
            for (start in edges.keys.sorted()) {
                val adj = edges[start] ?: continue
                for (edge in adj.sorted()) {
                    val end = endNodes[edge]
                    val weight = weights[edge]
                    println("Edge $edge: $start -> $end ($weight)")
                }
            }
            println("Nodes: ${nodes.size} edges: $edgeCount")
        }
    }

    companion object {
        /**
         * Number of steps to first look for starting points within
         */
        private const val NEARBY_STEPS = 20

        fun loadGraph(edges: List<Edge>, shortcuts: List<NavigationShortcut>): NavigationGraph {
            val builder = Builder()
            for (edge in edges) {
                val from = edge.from
                val to = edge.to
                val conditions = if (edge.requirements.isEmpty()) null else Condition.parse(edge.requirements, edge.debug)
                if (edge.actions.isEmpty()) {
                    val weight = if (edge.cost > 0) edge.cost else Distance.manhattan(from.x, from.y, to.x, to.y)
                    builder.addEdge(Tile(from.x, from.y, from.level), Tile(to.x, to.y, to.level), weight, listOf(BotWalkTo(to.x, to.y)), conditions)
                    builder.addEdge(Tile(to.x, to.y, to.level), Tile(from.x, from.y, from.level), weight, listOf(BotWalkTo(from.x, from.y)), conditions)
                } else {
                    builder.addEdge(Tile(from.x, from.y, from.level), Tile(to.x, to.y, to.level), edge.cost, ActionParser.parse(edge.actions, edge.debug), conditions)
                }
            }
            for (shortcut in shortcuts) {
                builder.add(shortcut)
            }
            return builder.build()
        }

        /**
         * The edges as they are in the config files, before being turned into actions and conditions.
         */
        class Edge(
            val from: Tile,
            val to: Tile,
            val cost: Int,
            val actions: List<Pair<String, Map<String, Any>>>,
            val requirements: List<Pair<String, List<Map<String, Any>>>>,
            val debug: String,
        )

        fun parseEdges(paths: List<String>): List<Edge> {
            val edges = ArrayList<Edge>()
            for (path in paths) {
                Config.fileReader(path) {
                    while (nextPair()) {
                        val list = key()
                        assert(list == "edges") { "Expected edges list, got: $list ${exception()}" }
                        while (nextElement()) {
                            var from = Tile.EMPTY
                            var to = Tile.EMPTY
                            var cost = 0
                            val actions: MutableList<Pair<String, Map<String, Any>>> = mutableListOf()
                            val requirements = mutableListOf<Pair<String, List<Map<String, Any>>>>()
                            while (nextEntry()) {
                                when (val key = key()) {
                                    "from" -> from = readTile()
                                    "to" -> to = readTile()
                                    "cost" -> cost = int()
                                    "actions" -> actions(actions)
                                    "requires" -> requirements(requirements)
                                    else -> throw IllegalArgumentException("Unexpected key: '$key' ${exception()}")
                                }
                            }
                            val debug = if (actions.isEmpty() && requirements.isEmpty()) "" else exception()
                            edges.add(Edge(from, to, cost, actions, requirements, debug))
                        }
                    }
                }
            }
            return edges
        }

        fun ConfigReader.readTile(): Tile {
            var x = 0
            var y = 0
            var level = 0
            while (nextEntry()) {
                when (val key = key()) {
                    "x" -> x = int()
                    "y" -> y = int()
                    "level" -> level = int()
                    else -> throw IllegalArgumentException("Unexpected key: '$key' ${exception()}")
                }
            }
            return Tile(x, y, level)
        }
    }
}

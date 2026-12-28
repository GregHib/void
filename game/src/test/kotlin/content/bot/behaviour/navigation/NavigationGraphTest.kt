package content.bot.behaviour.navigation

import content.bot.behaviour.condition.BotAtTile
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.AreaDefinition
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.area.Rectangle
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavigationGraphTest {

    @Test
    fun `Shortest path is found`() {
        /*

               B
          10 / |
            A  | 1
           1 \ |
               C

         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val ab = builder.addEdge(a, b, 10)
        val ac = builder.addEdge(a, c, 1)
        val cb = builder.addEdge(c, b, 1)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(a), b)
        assertTrue(success)
        assertEquals(listOf(ac, cb), output)
    }

    @Test
    fun `Branching path`() {
        /*
                  6
               B-----E
           2 / |5  / |  \ 9
            A  |  /3 |1  C
           8 \ | /   |  / 3
               D-----F
                  2
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val d = 3
        val e = 4
        val f = 5
        val ab = builder.addEdge(a, b, 2)
        builder.addEdge(a, d, 8)
        builder.addEdge(b, e, 6)
        val bd = builder.addEdge(b, d, 5)
        builder.addEdge(d, e, 3)
        val df = builder.addEdge(d, f, 2)
        builder.addEdge(e, f, 1)
        builder.addEdge(e, c, 9)
        val fc = builder.addEdge(f, c, 3)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(a), c)
        assertTrue(success)
        assertEquals(listOf(ab, bd, df, fc), output)
    }

    @Test
    fun `Differing starting location`() {
        /*
              1
           -------
          / 2     \
          G---D   |
       2  |   | 1 |
          F   B--/
       3  |  /
          C / 1
       4  |/
          A
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val d = 3
        val e = 4
        val f = 5
        val g = 6
        builder.addEdge(a, b, 1)
        builder.addEdge(c, a, 4)
        val bd = builder.addEdge(b, d, 1)
        builder.addEdge(b, e, 3)
        builder.addEdge(f, c, 5)
        builder.addEdge(d, g, 2)
        val gb = builder.addEdge(g, b, 1)
        val fg = builder.addEdge(f, g, 2)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(f), d)
        assertTrue(success)
        assertEquals(listOf(fg, gb, bd), output)
    }

    @Test
    fun `Condition is avoided if failed`() {
        /*
                  3
               B-----C
           7 / |8  / |
            A  |  /2 |6
           1 \ | /   |
               E-----D
                 7-X
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val d = 3
        val e = 4
        builder.addEdge(a, b, 7)
        val ae = builder.addEdge(a, e, 1)
        builder.addEdge(b, e, 8)
        builder.addEdge(b, c, 3)
        val cd = builder.addEdge(c, d, 6)
        val ec = builder.addEdge(e, c, 2)
        builder.addEdge(e, d, 7, conditions = listOf(BotAtTile(100)))
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(a), d)
        assertTrue(success)
        assertEquals(listOf(ae, ec, cd), output)
    }

    @Test
    fun `Can only traverse in one direction`() {
        /*
               B
           1 /
            A
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        builder.addEdge(a, b, 10)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(b), a)
        Assertions.assertFalse(success)
    }

    @Test
    fun `Single edge path without weights`() {
        /*
            B
          1 |
            A
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val ab = builder.addEdge(a, b, 0)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(a), b)
        assertTrue(success)
        assertEquals(listOf(ab), output)
    }

    @Test
    fun `Multiple starting points`() {
        /*
              1
           -------
          / 2     \
          G---D   |
       2  |   | 1 |
          F   B--/
       3  |  /
          C / 1
       4  |/
          A
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val d = 3
        val e = 4
        val f = 5
        val g = 6
        val ab = builder.addEdge(a, b, 1)
        builder.addEdge(c, a, 4)
        val bd = builder.addEdge(b, d, 1)
        builder.addEdge(b, e, 3)
        builder.addEdge(f, c, 5)
        builder.addEdge(d, g, 2)
        builder.addEdge(g, b, 1)
        builder.addEdge(f, g, 2)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, setOf(NavigationGraph.Node(f), NavigationGraph.Node(a)), d)
        assertTrue(success)
        assertEquals(listOf(ab, bd), output)
    }

    @Test
    fun `Find returns shortest path`() {
        val builder = NavigationGraph.Builder()

        val a = Tile(0)
        val b = Tile(1)
        val c = Tile(2)

        builder.addBiEdge(a, b, weight = 1, actions = emptyList())
        builder.addBiEdge(b, c, weight = 1, actions = emptyList())
        builder.addBiEdge(a, c, weight = 10, actions = emptyList())

        val graph = builder.build()
        val player = Player()
        player.tile = a

        val path = mutableListOf<Int>()
        val found = graph.find(player, path, start = NavigationGraph.Node(0), target = 2)

        assertTrue(found)
        assertEquals(listOf(0, 2), path)
    }

    @Test
    fun `Find respects edge conditions`() {
        val builder = NavigationGraph.Builder()

        val a = Tile(0)
        val b = Tile(1)

        builder.addEdge(
            from = a,
            to = b,
            weight = 1,
            actions = emptyList(),
            conditions = listOf(BotAtTile(100)),
        )

        val graph = builder.build()
        val player = Player()
        player.tile = a

        val path = mutableListOf<Int>()
        val found = graph.find(player, path, start = NavigationGraph.Node(0), target = 1)

        Assertions.assertFalse(found, "Edge condition blocks traversal")
        assertTrue(path.isEmpty())
    }

    @Test
    fun `Starting points include nearby tiles`() {
        val builder = NavigationGraph.Builder()

        val a = Tile(1, 1)
        val b = Tile(20, 20)
        val c = Tile(100, 100)

        builder.add(a)
        builder.add(b)
        builder.add(c)

        val graph = builder.build()
        val player = Player()
        player.tile = Tile(10, 10)

        val starts = graph.startingPoints(player)

        assertTrue(starts.contains(NavigationGraph.Node(1, 9)))
        assertTrue(starts.contains(NavigationGraph.Node(2, 10)))
        Assertions.assertFalse(starts.contains(NavigationGraph.Node(3, 90)))
    }

    @Test
    fun `Unreachable nearby nodes are excluded from starting points`() {
        val builder = NavigationGraph.Builder()
        val a = Tile(1, 1)
        val b = Tile(20, 20)
        builder.add(a)
        builder.add(b)

        val graph = builder.build()
        val player = Player()
        player.tile = Tile(10, 10)

        val starts = graph.startingPoints(player) { if (it == a) null else 10 }

        Assertions.assertFalse(starts.contains(NavigationGraph.Node(1, 9)))
        assertTrue(starts.contains(NavigationGraph.Node(2, 10)))
    }

    @Test
    fun `Starting points cost the distance walked to them`() {
        val builder = NavigationGraph.Builder()
        builder.add(Tile(12, 10))

        val graph = builder.build()
        val player = Player()
        player.tile = Tile(10, 10)

        val starts = graph.startingPoints(player) { 90 }

        assertTrue(starts.contains(NavigationGraph.Node(1, 90)))
    }

    @Test
    fun `Starting points are reached through an edge when it's cheaper than walking`() {
        val builder = NavigationGraph.Builder()
        val crossing = builder.addEdge(1, 2, weight = 5)
        val onwards = builder.addEdge(2, 3, weight = 10)

        val graph = builder.build()
        val path = mutableListOf<Int>()
        val start = setOf(NavigationGraph.Node(1, 1), NavigationGraph.Node(2, 90))
        val found = graph.find(Player(), path, start, target = 3)

        assertTrue(found)
        assertEquals(listOf(crossing, onwards), path)
    }

    @Test
    fun `Shortcut adds starting point when requirements met`() {
        Areas.set(mapOf("town" to AreaDefinition("town", Rectangle(75, 75, 75, 75), setOf())), mapOf(), mapOf())

        val shortcut = NavigationShortcut(
            id = "teleport",
            weight = 1,
            timeout = 50,
            requires = listOf(BotAtTile(50, 50)),
            produces = setOf("area:town"),
        )

        val builder = NavigationGraph.Builder()
        builder.add(Tile(75, 75))
        val edge = builder.add(shortcut)

        val graph = builder.build()
        val player = Player()
        player.tile = Tile(50, 50)

        val starts = graph.startingPoints(player)

        assertTrue(starts.contains(NavigationGraph.Node(edge)))
    }

    @Test
    fun `Path reconstruction produces correct edge order`() {
        val builder = NavigationGraph.Builder()

        val a = Tile(0)

        val e1 = builder.addEdge(0, 1, weight = 1)
        val e2 = builder.addEdge(1, 2, weight = 1)

        val graph = builder.build()
        val player = Player()
        player.tile = a

        val path = mutableListOf<Int>()
        val found = graph.find(player, path, start = NavigationGraph.Node(0), target = 2)

        assertTrue(found)
        assertEquals(listOf(e1, e2), path)
    }

    @Test
    fun `Complex route`() {
        /*
         */
        val builder = NavigationGraph.Builder()
        val a = 0
        val b = 1
        val c = 2
        val d = 3
        val e = 4
        val f = 5
        val g = 6
        val h = 7
        val i = 8
        val j = 9
        val k = 10
        val l = 11
        val m = 12
        builder.addEdge(a, b, 12)
        builder.addEdge(b, c, 13)
        builder.addEdge(c, d, 13)
        builder.addEdge(d, e, 18)
        builder.addEdge(e, f, 11)
        builder.addEdge(f, g, 10)
        builder.addEdge(g, h, 8)
        builder.addEdge(h, i, 7)
        val aj = builder.addEdge(a, j, 2)
        val jk = builder.addEdge(j, k, 5)
        val kl = builder.addEdge(k, l, 7)
        val lm = builder.addEdge(l, m, 9)
        val mh = builder.addEdge(m, h, 6)
//        builder.print()

        val output = mutableListOf<Int>()
        val success = builder.build().find(Player(), output, NavigationGraph.Node(a), h)
        assertTrue(success)
        assertEquals(listOf(aj, jk, kl, lm, mh), output)
    }
}

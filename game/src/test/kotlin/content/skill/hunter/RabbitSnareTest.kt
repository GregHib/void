package content.skill.hunter

import FakeRandom
import WorldTest
import containsMessage
import itemOption
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RabbitSnareTest : WorldTest() {

    private val hole = Tile(2328, 3524)

    @Test
    fun `Can't flush a rabbit without a ferret`() {
        val player = createPlayer(hole.addY(1))

        player.objectOption(GameObjects.find(hole, "rabbit_hole"), "Flush")
        tick(3)

        assertTrue(player.containsMessage("I'm too big to get in there"))
        assertNotNull(GameObjects.findOrNull(hole, "rabbit_hole"))
    }

    @Test
    fun `Flushed rabbit is caught by a snare in its path`() {
        // Ferret stays; rabbit leaves the first hole of the warren for the second
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        // Runs from 2323, 3533 to 2336, 3525
        val snare = Tile(2329, 3529)
        val player = createPlayer(snare)
        player.levels.set(Skill.Hunter, 27)
        player.inventory.add("rabbit_snare", "ferret")

        player.itemOption("Lay", "rabbit_snare")
        tick(4)
        assertTrue(GameObjects.at(snare).any { it.id == "rabbit_snare" })

        player.objectOption(GameObjects.find(hole, "rabbit_hole"), "Flush")
        tick(40)

        assertTrue(player.containsMessage("You place a ferret down the rabbit hole"))
        assertEquals(1, player.inventory.count("ferret"))
        val caught = GameObjects.at(snare).firstOrNull { it.id == "rabbit_snare_caught" }
        assertNotNull(caught)

        player.objectOption(caught, "Check")
        tick(15)

        assertEquals(1, player.inventory.count("rabbit_snare"))
        assertEquals(1, player.inventory.count("rabbit_foot"))
        assertEquals(1, player.inventory.count("raw_rabbit"))
        assertEquals(1, player.inventory.count("bones"))
        assertEquals(144.0, player.experience.get(Skill.Hunter))
    }

    @Test
    fun `Rabbit escapes when no snare is in its path`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(hole.addY(1))
        player.levels.set(Skill.Hunter, 27)
        player.inventory.add("ferret")

        player.objectOption(GameObjects.find(hole, "rabbit_hole"), "Flush")
        tick(4)

        assertTrue(player.containsMessage("You place a ferret down the rabbit hole"))
        // The hole the rabbit left is empty for a while
        val exit = Tile(2323, 3533)
        assertNotNull(GameObjects.findOrNull(exit, "rabbitless_hole"))
        tick(12)
        assertNotNull(GameObjects.findOrNull(exit, "rabbit_hole"))
        assertEquals(1, player.inventory.count("ferret"))
    }

    @Test
    fun `Flushing needs level 27 Hunter`() {
        val player = createPlayer(hole.addY(1))
        player.inventory.add("ferret")

        player.objectOption(GameObjects.find(hole, "rabbit_hole"), "Flush")
        tick(5)

        assertTrue(player.containsMessage("You need to have a Hunter level of 27"))
        assertFalse(player.containsMessage("You place a ferret"))
    }

    @Test
    fun `Rabbit stays in its own warren`() {
        // Picks the last hole found each time
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val northWest = Tile(2320, 3627)
        val player = createPlayer(northWest.addY(1))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("ferret")

        player.objectOption(GameObjects.find(northWest, "rabbit_hole"), "Flush")
        tick(5)

        assertTrue(player.containsMessage("You place a ferret down the rabbit hole"))
        val ring = listOf(Tile(2308, 3633), Tile(2313, 3628), Tile(2314, 3639), Tile(2322, 3638), Tile(2326, 3632))
        assertEquals(1, ring.count { GameObjects.findOrNull(it, "rabbitless_hole") != null })
        // Holes of the warren to the south-east are within reach but aren't part of this one
        assertNotNull(GameObjects.findOrNull(Tile(2328, 3612), "rabbit_hole"))
        assertNotNull(GameObjects.findOrNull(Tile(2334, 3613), "rabbit_hole"))
    }

    @Test
    fun `Ferret can run away`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(hole.addY(1))
        player.levels.set(Skill.Hunter, 27)
        player.inventory.add("ferret")

        player.objectOption(GameObjects.find(hole, "rabbit_hole"), "Flush")
        tick(5)

        assertTrue(player.containsMessage("There is no sign of your ferret"))
        assertEquals(0, player.inventory.count("ferret"))
    }

    @Test
    fun `Release a ferret`() {
        val player = createPlayer()
        player.inventory.add("ferret")

        player.itemOption("Release", "ferret")
        tick()

        assertFalse(player.inventory.contains("ferret"))
        assertTrue(player.containsMessage("You release the ferret"))
    }
}

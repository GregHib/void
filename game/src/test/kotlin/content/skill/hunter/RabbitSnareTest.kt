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
        // Runs from 2323, 3533 to 2329, 3537
        val snare = Tile(2326, 3535)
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

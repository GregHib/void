package content.area.karamja.kharazi_jungle

import FakeRandom
import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class KharaziJungleTest : WorldTest() {

    @Test
    fun `Cutting down a tree moves through it`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val tree = plant("jungle_tree_2")
        val player = createPlayer(tree.tile.addY(1))
        player.inventory.add("bronze_hatchet")

        player.objectOption(tree, "Chop-down")
        tick(8)

        assertFalse(GameObjects.contains(tree))
        assertEquals(tree.tile, player.tile)
        assertEquals(1, player.inventory.count("logs"))
    }

    @Test
    fun `Bushes can't be cut without a machete`() {
        val bush = plant("jungle_bush")
        val player = createPlayer(bush.tile.addY(1))
        player.inventory.add("bronze_hatchet")

        player.objectOption(bush, "Chop-down")
        tick(8)

        assertTrue(GameObjects.contains(bush))
        assertEquals(bush.tile.addY(1), player.tile)
        assertTrue(player.containsMessage("You need a machete"))
    }

    @Test
    fun `Hacking a bush moves through it`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val bush = plant("jungle_bush")
        val player = createPlayer(bush.tile.addY(1))
        player.inventory.add("machete")

        player.objectOption(bush, "Chop-down")
        tick(8)

        assertFalse(GameObjects.contains(bush))
        assertEquals(bush.tile, player.tile)
        assertEquals(100.0, player.experience.get(Skill.Woodcutting))
        assertEquals(1, player.inventory.count("logs"))
    }

    private fun plant(id: String) = Tile(2755, 2932).toCuboid(190, 12).asSequence()
        .filter { Collisions[it.x, it.y + 1, 0] == 0 }
        .firstNotNullOf { tile -> GameObjects.at(tile).firstOrNull { it.id == id && it.tile == tile } }
}

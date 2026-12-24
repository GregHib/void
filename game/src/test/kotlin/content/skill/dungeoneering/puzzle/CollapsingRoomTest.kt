package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.type.Tile

class CollapsingRoomTest : DungeonPuzzleTest() {

    @Test
    fun `Rocks fall again after being cleared`() {
        openRoom("collapsing_room", "ns")
        val tile = tile(7, 5)
        clear(tile)

        tick(12)

        assertTrue(rock(tile)?.id?.startsWith("collapsed_tunnel_rocks_1x1_") ?: false)
    }

    @Test
    fun `Falling rocks push players back`() {
        openRoom("collapsing_room", "ns", rotation = 1)
        val tile = tile(7, 5)
        clear(tile)
        player.tele(tile)
        val health = player.levels.get(Skill.Constitution)

        tick(12)

        assertNotEquals(tile, player.tile)
        assertTrue(player.levels.get(Skill.Constitution) < health)
        assertTrue(rock(tile) != null)
    }

    @Test
    fun `Rocks don't fall by repaired struts`() {
        openRoom("collapsing_room", "ns")
        val tile = tile(7, 5)
        clear(tile)
        player.tele(tile)
        val strut = GameObjects.at(tile(6, 5)).first { it.id.startsWith("collapsed_tunnel_strut_broken") }
        use(strut, "Repair", 5)
        assertMessage("You successfully repair the support strut.")

        tick(20)

        assertEquals(null, rock(tile))
    }

    private fun rock(tile: Tile): GameObject? = GameObjects.getLayer(tile, ObjectLayer.GROUND)

    private fun clear(tile: Tile) {
        player.tele(tile(7, 6))
        for (attempt in 0 until 20) {
            val rock = rock(tile) ?: return
            use(rock, "Destroy", 5)
        }
        error("Unable to clear rocks")
    }
}

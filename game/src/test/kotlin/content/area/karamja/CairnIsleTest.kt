package content.area.karamja

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class CairnIsleTest : WorldTest() {

    @Test
    fun `Climb the rockslide both ways`() {
        val player = createPlayer(Tile(2795, 2979))
        val east = GameObjects.find(Tile(2794, 2979), "cairn_isle_rocks")

        player.objectOption(east, "Climb")
        tick(5)
        assertEquals(Tile(2795, 2979), player.tile)

        player.levels.set(Skill.Agility, 15)
        player.objectOption(east, "Climb")
        tick(5)
        assertEquals(Tile(2791, 2979), player.tile)

        player.objectOption(GameObjects.find(Tile(2792, 2979), "cairn_isle_rocks"), "Climb")
        tick(5)
        assertEquals(Tile(2795, 2979), player.tile)
    }
}

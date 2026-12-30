package content.area.asgarnia.burthorpe

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class HeroesGuildTest : WorldTest() {

    @Test
    fun `Climb up out of the basement`() {
        val player = createPlayer(Tile(2893, 9907))
        val ladder = GameObjects.find(Tile(2892, 9907), "ladder_from_cellar_directional")

        player.objectOption(ladder, "Climb-up")
        tick(5)

        assertEquals(Tile(2893, 3507), player.tile)
    }
}

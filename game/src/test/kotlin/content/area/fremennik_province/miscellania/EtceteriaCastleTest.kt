package content.area.fremennik_province.miscellania

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class EtceteriaCastleTest : WorldTest() {

    @Test
    fun `Climb the castle stairs and back`() {
        val player = createPlayer(Tile(2614, 3866))

        player.objectOption(GameObjects.at(Tile(2613, 3867)).first { it.intId == 1738 }, "Climb-up")
        tick(5)
        assertEquals(Tile(2615, 3867, 1), player.tile)

        player.objectOption(GameObjects.at(Tile(2614, 3867, 1)).first { it.intId == 1740 }, "Climb-down")
        tick(5)
        assertEquals(Tile(2614, 3866), player.tile)
    }
}

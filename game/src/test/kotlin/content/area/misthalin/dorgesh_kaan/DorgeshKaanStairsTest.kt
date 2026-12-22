package content.area.misthalin.dorgesh_kaan

import WorldTest
import content.entity.obj.ObjectTeleports
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.type.Tile

class DorgeshKaanStairsTest : WorldTest() {

    private val city = Tile(2688, 5248).toCuboid(64, 128)

    @TestFactory
    fun `Climb every staircase and back`() = get<ObjectTeleports>().get("Climb-up").values.filter { it.tile.copy(level = 0) in city }.map { up ->
        dynamicTest("${up.id} ${up.tile}") {
            val down = get<ObjectTeleports>().get("Climb-down").values.first { it.to.level == up.tile.level && it.tile.level == up.to.level && it.to in GameObjects.at(up.tile).first { obj -> obj.id == up.id || obj.intId.toString() == up.id }.let { obj -> Tile(obj.x - 1, obj.y - 1, obj.level).toCuboid(obj.width + 2, obj.height + 2) } }
            val player = createPlayer(down.to)

            player.objectOption(GameObjects.at(up.tile).first { it.intId.toString() == up.id }, "Climb-up")
            tick(8)
            assertEquals(up.to, player.tile)

            player.objectOption(GameObjects.at(down.tile).first { it.intId.toString() == down.id }, "Climb-down")
            tick(8)
            assertEquals(down.to, player.tile)
        }
    }
}

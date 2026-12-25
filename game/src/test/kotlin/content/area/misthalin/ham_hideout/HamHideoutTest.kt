package content.area.misthalin.ham_hideout

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HamHideoutTest : WorldTest() {

    @Test
    fun `Cannot open locked trapdoor`() {
        val player = createPlayer(Tile(3165, 3252))
        val trapdoor = GameObjects.add("ham_hideout_trapdoor_closed", Tile(3165, 3252))

        player.objectOption(trapdoor, "Open")
        tick()

        assertTrue(player.containsMessage("This trapdoor seems totally locked."))
        assertNotNull(GameObjects.findOrNull(trapdoor.tile, "ham_hideout_trapdoor_closed"))
    }

    @Test
    fun `Closed trapdoor still requires lockpicking after being opened`() {
        val player = createPlayer(Tile(3165, 3252))
        val trapdoor = GameObjects.add("ham_hideout_trapdoor", Tile(3165, 3252))

        player.objectOption(trapdoor, "Pick-lock")
        tick(7)
        assertTrue(player["ham_hideout_trapdoor_opened", false])

        player.objectOption(trapdoor, "Close")
        tick()
        assertFalse(player["ham_hideout_trapdoor_opened", false])

        player.objectOption(trapdoor, "Open")
        tick()

        assertTrue(player.containsMessage("This trapdoor seems totally locked."))
    }

    @Test
    fun `Cannot open prison door directly from inside`() {
        val player = createPlayer(Tile(3183, 9612))
        val door = GameObjects.find(Tile(3183, 9611), "door_ham_hideout_closed")

        player.objectOption(door, "Open")
        tick()

        assertTrue(player.containsMessage("This door seems very secure."))
    }
}

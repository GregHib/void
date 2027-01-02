package content.skill.crafting

import WorldTest
import containsMessage
import itemOnObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import walk
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SandPitTest : WorldTest() {

    @ParameterizedTest(name = "{0}")
    @CsvSource(
        "Yanille, 10814, 2542, 3103",
        "Zanaris, 1344, 2439, 4442",
        "Entrana, 2645, 2816, 3341",
        "Rellekka, 4373, 2667, 3707",
        "Dorgesh-Kaan, 22726, 2713, 5264",
    )
    fun `Fill every bucket at a sandpit`(name: String, id: Int, x: Int, y: Int) {
        val player = createPlayer(Tile(x - 1, y))
        player.inventory.add("bucket", 3)
        player.inventory.add("jug")

        player.itemOnObject(GameObjects.find(Tile(x, y)) { it.intId == id }, itemSlot = 0)
        tickIf { player.inventory.contains("bucket") }

        assertEquals(3, player.inventory.count("bucket_of_sand"))
        assertEquals(0, player.inventory.count("bucket"))
        assertEquals(1, player.inventory.count("jug"))
        assertTrue(player.containsMessage("You fill the bucket with sand."))
    }

    @Test
    fun `Only buckets can be filled with sand`() {
        val player = createPlayer(Tile(2541, 3103))
        val containers = listOf("jug", "bowl", "vial", "bucket_of_water")
        containers.forEach { player.inventory.add(it) }
        val sandpit = GameObjects.find(Tile(2542, 3103), "handsand_sandpit_anim")

        for (slot in containers.indices) {
            player.itemOnObject(sandpit, itemSlot = slot)
            tick(3)
        }

        containers.forEach { assertTrue(player.inventory.contains(it)) }
        assertFalse(player.inventory.contains("bucket_of_sand"))
    }

    @Test
    fun `Each bucket takes two ticks and walking away stops filling`() {
        val player = createPlayer(Tile(2541, 3103))
        player.inventory.add("bucket", 28)

        player.itemOnObject(GameObjects.find(Tile(2542, 3103), "handsand_sandpit_anim"), itemSlot = 0)
        tickIf { !player.inventory.contains("bucket_of_sand") }
        tick(4)
        assertEquals(3, player.inventory.count("bucket_of_sand"))

        player.walk(Tile(2539, 3103))
        tick(6)

        assertEquals(3, player.inventory.count("bucket_of_sand"))
        assertEquals(25, player.inventory.count("bucket"))
    }
}

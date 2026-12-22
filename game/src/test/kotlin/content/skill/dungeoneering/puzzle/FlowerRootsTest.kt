package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObject

class FlowerRootsTest : DungeonPuzzleTest() {

    @Test
    fun `Chop plants matching the central flower`() {
        openRoom("flower_roots", "ns")
        val count = room.objects(dungeon, "overgrown_garden_small_plant_").size
        val plant = plant { it != colour("overgrown_garden_main_plant_") }
        player.tele(nextTo(plant))
        use(plant, "Chop", 2)
        assertEquals(count, room.objects(dungeon, "overgrown_garden_small_plant_").size)

        tickIf(200) { matching() == null }
        val match = matching()!!
        player.tele(nextTo(match))
        use(match, "Chop", 6)
        assertMessage("You cut down the flower.")
        assertEquals(count - 1, room.objects(dungeon, "overgrown_garden_small_plant_").size)
    }

    @Test
    fun `Uproot the central flower`() {
        openRoom("flower_roots", "ns")
        val flower = obj("overgrown_garden_main_plant_")
        player.tele(nextTo(flower))
        use(flower, "Uproot", 12)

        assertTrue(room.solved)
        assertTrue(room.objects(dungeon, "overgrown_garden_main_plant_", "overgrown_garden_small_plant_").isEmpty())
        assertMessage("You sever the plant's roots, killing it.")
    }

    private fun colour(prefix: String) = obj(prefix).id.substringAfterLast("_")

    private fun plant(colour: (String) -> Boolean) = room.objects(dungeon, "overgrown_garden_small_plant_").first { colour(it.id.substringAfterLast("_")) }

    /**
     * Plant which will still match by the time it's reached
     */
    private fun matching(): GameObject? {
        val main = obj("overgrown_garden_main_plant_").id
        if (main.contains("_to_") || room.state !in setOf(0, 1, 7, 8)) {
            return null
        }
        return room.objects(dungeon, "overgrown_garden_small_plant_").firstOrNull { !it.id.contains("_to_") && it.id.substringAfterLast("_") == main.substringAfterLast("_") }
    }
}

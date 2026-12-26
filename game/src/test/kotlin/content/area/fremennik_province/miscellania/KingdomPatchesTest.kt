package content.area.fremennik_province.miscellania

import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

class KingdomPatchesTest : WorldTest() {

    private fun regent(tile: Tile, item: String, royalTrouble: Boolean = true): Player {
        val player = createPlayer(tile)
        player["throne_of_miscellania"] = "completed"
        if (royalTrouble) {
            player["royal_trouble"] = "completed"
        }
        player.levels.set(Skill.Herblore, 30)
        player.levels.set(Skill.Farming, 99)
        player.inventory.add(item)
        return player
    }

    @Test
    fun `Rake the King's garden until it needs weeding again`() {
        for ((patch, tile) in listOf("kingdom_patch_flax" to Tile(2524, 3852), "kingdom_patch_herbs" to Tile(2526, 3848))) {
            val player = regent(tile.addY(-1), "rake")

            player.itemOnObject(GameObjects.find(tile, patch), 0)
            tick(14)

            assertEquals(3, player[patch, 0], patch)
            assertEquals(3, player.inventory.count("weeds"), patch)
            assertEquals(35, player["kingdom_approval", 0], patch)
            assertFalse(player.containsMessage("Nothing interesting happens"), patch)

            player.itemOnObject(GameObjects.find(tile, patch), 0)
            tick(4)
            assertEquals(3, player.inventory.count("weeds"), patch)

            tick(160)
            assertEquals(0, player[patch, 0], patch)
        }
    }

    @Test
    fun `Weeding needs a level of 30 Herblore`() {
        val player = regent(Tile(2524, 3851), "rake")
        player.levels.set(Skill.Herblore, 29)

        player.itemOnObject(GameObjects.find(Tile(2524, 3852), "kingdom_patch_flax"), 0)
        tick(6)

        assertEquals(0, player.inventory.count("weeds"))
    }

    @Test
    fun `Rake the Queen's farm`() {
        val player = regent(Tile(2580, 3862), "rake")

        player.objectOption(GameObjects.find(Tile(2581, 3862), "kingdom_patch_weedy"), "Rake")
        tick(14)

        assertEquals(35, player["kingdom_approval", 0])
    }

    @Test
    fun `Water the Queen's farm`() {
        val player = regent(Tile(2576, 3858), "watering_can_8")
        val patch = GameObjects.find(Tile(2577, 3858), "kingdom_patch_dry")

        repeat(3) {
            player.itemOnObject(patch, 0)
            tick(5)
        }

        assertEquals(34, player["kingdom_approval", 0])
        assertEquals(1, player.inventory.count("watering_can_6"))
    }

    @Test
    fun `Compost the Queen's farm`() {
        val player = regent(Tile(2578, 3866), "compost")

        player.itemOnObject(GameObjects.find(Tile(2579, 3866), "kingdom_patch_barren"), 0)
        tick(5)

        assertEquals(33, player["kingdom_approval", 0])
        assertEquals(1, player.inventory.count("bucket"))
        assertFalse(player.containsMessage("Nothing interesting happens"))
    }

    @Test
    fun `The Queen's farm needs her approval`() {
        val player = regent(Tile(2578, 3866), "compost", royalTrouble = false)

        player.itemOnObject(GameObjects.find(Tile(2579, 3866), "kingdom_patch_barren"), 0)
        tick(5)

        assertNotNull(player.dialogue)
        assertEquals(1, player.inventory.count("compost"))
        assertEquals(32, player["kingdom_approval", 32])
    }
}

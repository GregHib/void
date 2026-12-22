package content.skill.dungeoneering.puzzle

import itemOnObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

class FishingFerretTest : DungeonPuzzleTest() {

    @Test
    fun `Catch and cook vile fish`() {
        openRoom("fishing_ferret", "nes")
        val spot = obj("bait_the_plate_fishing_spot")
        use(spot, "Fish")
        assertMessage("You will need feathers to lure any fish here.")

        player.inventory.add("feather_dungeoneering", 2)
        use(spot, "Fish", 12)

        assertEquals(2, player.inventory.count("raw_vile_fish"))
        assertEquals(0, player.inventory.count("feather_dungeoneering"))

        player.inventory.remove("raw_vile_fish")
        val fire = obj("fire_dungeoneering")
        player.itemOnObject(fire, player.inventory.indexOf("raw_vile_fish"))
        tick(20)
        assertEquals(1, player.inventory.count("vile_fish"))
        assertMessage("You cook the fish.")
    }

    @Test
    fun `Lure ferret onto the plate`() {
        openRoom("fishing_ferret", "nes", rotation = 1)
        val ferret = npc("rand_bait_the_plate_critter")
        val end = obj("bait_the_plate_end")
        val tiles = room.objects(dungeon, "bait_the_plate_")
        for (hole in tiles.filter { it.id.contains("hole") }) {
            hole.replaceWithTile()
        }
        player.inventory.add("vile_fish")
        player.tele(tile(8, 3))
        tick()

        player.itemOnObject(end, player.inventory.indexOf("vile_fish"))
        tickIf { !room.solved }

        assertEquals(end.tile, ferret.tile)
        assertTrue(room.objects(dungeon, "bait_the_plate_end_2").isNotEmpty())
        assertMessage("You hear a click as the ferret steps on the pressure plate.")
    }

    @Test
    fun `Holes stop the ferret`() {
        openRoom("fishing_ferret", "nes")
        val ferret = npc("rand_bait_the_plate_critter")
        val end = obj("bait_the_plate_end")
        end.hole(ferret.tile.add(end.tile.delta(ferret.tile).toDirection()))
        player.inventory.add("vile_fish")
        player.tele(tile(8, 3))
        tick()

        player.itemOnObject(end, player.inventory.indexOf("vile_fish"))
        tick(20)

        assertFalse(room.solved)
        assertTrue(room.npcs(dungeon, "rand_bait_the_plate_bait").isEmpty())
    }

    private fun GameObject.replaceWithTile() {
        createObject("bait_the_plate_floortile_frozen", tile, shape, rotation)
    }

    private fun GameObject.hole(tile: Tile) {
        createObject("bait_the_plate_hole_frozen", tile, shape, rotation)
    }
}

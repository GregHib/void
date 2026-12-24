package content.skill.dungeoneering.puzzle

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class UnhappyGhostTest : DungeonPuzzleTest() {

    @Test
    fun `Repair the tomb to free the ghost`() {
        openRoom("unhappy_ghost", "ns")
        restore("ransacked_tomb_coffin_${dungeon.theme}", "Unlock")
        restore("ransacked_tomb_coffin_open", "Bless-remains")
        restore("ransacked_tomb_pillar_damaged", "Repair")
        restore("ransacked_tomb_large_pot_broken", "Repair")
        val chest = obj("ransacked_tomb_chest")
        use(chest, "Fill", 15)
        assertMessage("You have nothing to put in there.")
        assertFalse(room.solved)

        assertTrue(FloorItems.at(tile(5, 9)).any { it.id == "antique_ring" })
        player.inventory.add("antique_ring")
        use(chest, "Fill", 15)

        assertTrue(room.solved)
        assertTrue(room.npcs(dungeon, "ghost_dungeoneering").isEmpty())
        assertMessage("The ghost rests in peace once more")
    }

    private fun restore(prefix: String, option: String) {
        val objects = room.objects(dungeon, prefix)
        assertTrue(objects.isNotEmpty()) { prefix }
        for (obj in objects) {
            use(obj, option, 20)
        }
        assertTrue(room.objects(dungeon, prefix).isEmpty()) { prefix }
    }
}

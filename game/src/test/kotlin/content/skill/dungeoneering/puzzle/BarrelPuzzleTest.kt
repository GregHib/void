package content.skill.dungeoneering.puzzle

import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

class BarrelPuzzleTest : DungeonPuzzleTest() {

    @Test
    fun `Fix the barrel`() {
        openRoom("barrel_puzzle", "ns")
        player.npcOption(npc("rand_fill_barrel_barrel_unfixed"), "Fix")
        tick(15)
        assertMessage("You need some barrel parts to fix that.")

        assertTrue(FloorItems.at(tile(8, 12)).any { it.id == "broken_barrel_bits" })
        player.inventory.add("broken_barrel_bits")
        player.npcOption(npc("rand_fill_barrel_barrel_unfixed"), "Fix")
        tick(15)

        assertTrue(room.npcs(dungeon, "rand_fill_barrel_barrel_unfixed").isEmpty())
        assertEquals(tile(5, 9), npc("rand_fill_barrel_barrel_main").tile)
        assertEquals(0, player.inventory.count("broken_barrel_bits"))
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1])
    fun `Push a barrel`(rotation: Int) {
        openRoom("barrel_puzzle", "ns", rotation = rotation)
        val barrel = room.npcs(dungeon, "rand_fill_barrel_barrel").first { it.tile == tile(5, 5) }
        player.tele(tile(5, 4))
        player.npcOption(barrel, "Push")
        tick(5)

        assertEquals(tile(5, 6), barrel.tile)
        assertEquals(tile(5, 5), player.tile)
        assertMessage("You successfully push the barrel.")
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 2, 3])
    fun `Push a full barrel onto the pressure plate`(rotation: Int) {
        openRoom("barrel_puzzle", "ns", rotation = rotation, seed = rotation)
        player.inventory.add("broken_barrel_bits")
        player.npcOption(npc("rand_fill_barrel_barrel_unfixed"), "Fix")
        tick(15)
        val barrel = npc("rand_fill_barrel_barrel_main")
        assertTrue(tile(4, 9) in area(tile(7, 1)))

        // Follow the running tap until full
        tickIf(300) {
            val column = column(barrel)
            val tap = (6..9).first { obj("fill_barrel_tap_good_").tile == tile(it, 10) }
            if (column != tap) {
                push(barrel, if (tap > column) 1 else -1)
            }
            barrel["barrel_fill", 0] < 10
        }
        assertFalse(room.solved)
        while (column(barrel) < 10) {
            push(barrel, 1)
        }
        tick(2)

        assertTrue(room.solved)
        assertEquals(listOf(barrel), room.npcs(dungeon, "rand_fill_barrel_barrel"))
        assertMessage("The weight of the full barrel")
    }

    private fun column(barrel: NPC) = (4..10).first { tile(it, 9) == barrel.tile }

    private fun push(barrel: NPC, direction: Int) {
        player.tele(tile(column(barrel) - direction, 9))
        player.npcOption(barrel, "Push")
        tick(4)
    }
}

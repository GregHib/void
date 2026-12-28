package content.skill.dungeoneering.puzzle

import itemOnItem
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import walk
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

/**
 * Puzzles which split a room in half rather than locking the doors
 */
class RoomCrossingTest : DungeonPuzzleTest() {

    @ParameterizedTest
    @CsvSource("ns,0", "nes,1", "esw,2", "nsw,3", "sw,0")
    fun `Push repaired statue onto the plate to extend the bridge`(exits: String, rotation: Int) {
        openRoom("statue_bridge", exits, rotation = rotation)
        player.tele(nextTo(obj("crossing_bridges_mining_rock")))
        use(obj("crossing_bridges_mining_rock"), "Mine")
        assertEquals(1, player.inventory.count("lump_of_stone_statue_bridge"))

        val broken = obj("crossing_bridges_statue_broken")
        val plate = obj("crossing_bridges_pressure_plate")
        val behind = broken.tile.minus(plate.tile.delta(broken.tile))
        player.tele(behind)
        use(broken, "Repair")
        assertMessage("You repair the statue.")

        val statue = npc("rand_crossing_bridges_statue_fixed")
        player.npcOption(statue, "Push")
        tick(5)

        assertMessage("The bridge extends and the room is now passable.")
        assertEquals(broken.tile, player.tile)
        assertTrue(room.npcs(dungeon, "rand_crossing_bridges_statue_fixed").isEmpty())
        assertTrue(room.objects(dungeon, "crossing_bridges_retracted_bridge").isEmpty())
        assertCrossable(obj("crossing_bridges_extended_bridge_${dungeon.theme}"))
    }

    @ParameterizedTest
    @CsvSource("ns,0", "nes,1", "esw,2", "nsw,3", "sw,0")
    fun `Jump over and repair broken bridge`(exits: String, rotation: Int) {
        openRoom("broken_plank_bridge", exits, rotation = rotation)
        val bridge = obj("inconvenient_planks_bridge_unfixed")
        val (start, end) = ends(bridge)
        player.tele(start)
        use(bridge, "Jump")
        assertEquals(end, player.tile)

        use(bridge, "Repair")
        assertMessage("You need something to repair the bridge with.")
        player.tele(nextTo(obj("inconvenient_planks_crate_wood")))
        use(obj("inconvenient_planks_crate_wood"), "Raid")
        assertEquals(1, player.inventory.count("wooden_plank"))
        player.tele(end)
        use(bridge, "Repair")
        assertMessage("You need five planks to repair the bridge.")

        player.inventory.add("wooden_plank", 4)
        use(bridge, "Repair")
        assertEquals(0, player.inventory.count("wooden_plank"))
        assertCrossable(obj("inconvenient_planks_bridge_fixed"))
    }

    @ParameterizedTest
    @CsvSource("ns,0", "nes,1", "esw,2", "nsw,3", "sw,0")
    fun `Secure and cross a tightrope`(exits: String, rotation: Int) {
        openRoom("grapple_tightrope", exits, rotation = rotation)
        for ((id, option) in listOf("tightrope_plant_fibre_crate" to "Plunder", "tightrope_broken_grapple_crate" to "Retrieve", "tightrope_anvil" to "Smith", "dungeoneering_spinning_wheel" to "Spin")) {
            player.tele(nextTo(obj(id)))
            use(obj(id), option, 8)
        }
        assertMessage("You repair the climbing hook head.")
        assertMessage("You spin the plant fibres into rope.")
        player.itemOnItem("meatcorn_rope", "climbing_hook_head")
        tick(4)
        assertEquals(1, player.inventory.count("climbing_hook"))

        val chasm = obj("tightrope_chasm_edges")
        val far = if (chasm.width > chasm.height) chasm.tile.addX(4) else chasm.tile.addY(4)
        player.tele(chasm.tile)
        use(chasm, "Grapple", 12)
        assertEquals(0, player.inventory.count("climbing_hook"))
        use(obj("tightrope_chasm_edges_bridged"), "Cross-the", 8)

        assertEquals(far, player.tile)
        assertMessage("Everyone can now cross the tightrope.")
    }

    private fun assertCrossable(bridge: GameObject) {
        val (start, end) = ends(bridge)
        player.tele(start)
        tick()
        player.walk(end)
        tick(10)
        assertEquals(end, player.tile)
    }

    /**
     * Tiles at both ends along the middle of the longest side
     */
    private fun ends(bridge: GameObject): Pair<Tile, Tile> = if (bridge.width > bridge.height) {
        bridge.tile.addX(-1) to bridge.tile.addX(bridge.width)
    } else {
        bridge.tile.addY(-1) to bridge.tile.addY(bridge.height)
    }
}

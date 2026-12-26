package content.activity.beacon_network

import WorldTest
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BeaconRepairsTest : WorldTest() {

    private class Repair(val variable: String, val id: String, val tile: Tile, val from: Tile, val skill: Skill, val level: Int, val materials: Map<String, Int>, val tool: String = "hammer")

    private val repairs = listOf(
        Repair("beacon_burthorpe_repaired", "beacon_burthorpe_pegs", Tile(2935, 3563), Tile(2934, 3563), Skill.Smithing, 56, mapOf("iron_bar" to 2)),
        Repair("beacon_death_plateau_repaired", "beacon_death_plateau_ladder", Tile(2953, 3623), Tile(2954, 3623), Skill.Construction, 42, mapOf("plank" to 2, "steel_nails" to 4)),
        Repair("beacon_god_wars_repaired", "beacon_god_wars_windbreak", Tile(2936, 3773), Tile(2935, 3773), Skill.Crafting, 60, mapOf("jute_fibre" to 3), tool = "needle"),
        Repair("beacon_chaos_temple_repaired", "beacon_chaos_temple_ladder", Tile(2955, 3835), Tile(2956, 3835), Skill.Smithing, 70, mapOf("iron_bar" to 2)),
        Repair("beacon_chaos_temple_repaired", "beacon_chaos_temple_ladder", Tile(2955, 3835), Tile(2956, 3835), Skill.Construction, 59, mapOf("plank" to 2, "bronze_nails" to 4)),
    )

    @TestFactory
    fun `Repairs need a level, a tool and materials`() = repairs.map { repair ->
        dynamicTest("${repair.id} with ${repair.skill}") {
            val player = createPlayer(repair.from)
            val target = GameObjects.find(repair.tile, repair.id)
            for ((item, amount) in repair.materials) {
                player.inventory.add(item, amount)
            }
            player.inventory.add(repair.tool)
            player.levels.set(repair.skill, repair.level - 1)
            player.objectOption(target, "Repair")
            tick(5)
            assertFalse(player[repair.variable, false])

            player.levels.set(repair.skill, repair.level)
            player.inventory.remove(repair.tool)
            player.objectOption(target, "Repair")
            tick(5)
            assertFalse(player[repair.variable, false])

            player.inventory.add(repair.tool)
            player.levels.set(repair.skill, repair.level + 5) // Drained by the cold beside the windbreak
            player.objectOption(target, "Repair")
            tick(10)
            assertTrue(player[repair.variable, false], "${player.tile} ${player["messages", emptyList<String>()]}")
            assertEquals(1, player.inventory.count(repair.tool))
            for (item in repair.materials.keys) {
                assertEquals(0, player.inventory.count(item))
            }
        }
    }

    @Test
    fun `Climb to and from each beacon`() {
        for ((variable, bottom, top) in listOf(
            Triple("beacon_burthorpe_repaired", Triple("beacon_burthorpe_pegs", Tile(2935, 3563), Tile(2934, 3563)), Triple("beacon_pegs_top", Tile(2940, 3563), Tile(2941, 3563))),
            Triple("beacon_death_plateau_repaired", Triple("beacon_death_plateau_ladder", Tile(2953, 3623), Tile(2954, 3623)), Triple("beacon_death_plateau_ladder_top", Tile(2950, 3623), Tile(2949, 3623))),
            Triple("beacon_chaos_temple_repaired", Triple("beacon_chaos_temple_ladder", Tile(2955, 3835), Tile(2956, 3835)), Triple("beacon_chaos_temple_ladder_top", Tile(2951, 3835), Tile(2950, 3835))),
        )) {
            val player = createPlayer(bottom.third)
            player[variable] = true
            player.objectOption(GameObjects.find(bottom.second, bottom.first), "Climb")
            tickIf(20) { player.tile != top.third }
            tick(2)
            player.objectOption(GameObjects.find(top.second, top.first), "Climb")
            tickIf(20) { player.tile != bottom.third }
        }
    }

    @Test
    fun `Climb to and from the god wars beacon`() {
        val player = createPlayer(Tile(2928, 3757))
        player.levels.set(Skill.Agility, 59)
        val bottom = GameObjects.find(Tile(2928, 3758), "godwars_handholds_bottom")
        player.objectOption(bottom, "Climb")
        tick(8)
        assertEquals(Tile(2928, 3757), player.tile)

        player.levels.set(Skill.Agility, 70)
        player.objectOption(bottom, "Climb")
        tickIf(20) { player.tile != Tile(2927, 3761) }
        tick(2)
        player.objectOption(GameObjects.find(Tile(2927, 3760), "godwars_handholds_top"), "Climb")
        tickIf(20) { player.tile != Tile(2928, 3757) }
    }
}

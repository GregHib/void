package content.minigame.herblore_habitat

import FakeRandom
import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class JadinkoTrackingTest : WorldTest() {

    private val setups = mapOf(
        "shadow" to Triple("shadow_vine", 475.0) { player: Player ->
            player["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
            player["habitat_feature"] = "abandoned_house"
        },
        "diseased" to Triple("corrupt_vine", 580.5) { player: Player ->
            player["farming_fruit_tree_patch_herblore_habitat"] = "banana_1"
            player["habitat_feature"] = "boneyard"
        },
        "camouflaged" to Triple("striped_vine", 600.0) { player: Player ->
            player["juju_hunter"] = 10
            player["farming_vine_bush_patch_herblore_habitat"] = "lergberry_1"
            player["habitat_feature"] = "standing_stones"
        },
    )

    private fun hunter(species: String = "shadow"): Player {
        val player = createPlayer(Tile(2955, 2895))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("noose_wand")
        setups.getValue(species).third(player)
        return player
    }

    private fun clue(tile: Tile): GameObject = assertNotNull(GameObjects.at(tile).firstOrNull { it.id.startsWith("jadinko_") }, "No clue at $tile")

    private fun Player.use(tile: Tile, option: String) {
        objectOption(clue(tile), option)
        tick(30)
    }

    private fun steps(trail: String) = Tables.get("jadinko_trails").rows().filter { it.rowId.substringBeforeLast("_") == trail }.sortedBy { it.rowId.substringAfterLast("_").toInt() }

    private fun tracks(player: Player) = Tables.get("jadinko_trails").rows().flatMap { it.stringListOrNull("tracks") ?: emptyList() }.toSet().filter { player[it, 0] != 0 }

    @BeforeEach
    fun setup() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
    }

    @TestFactory
    fun `Every trail leads to a bush`() = listOf("east", "west_north", "west_south", "west_east").map { trail ->
        dynamicTest("Follow $trail trail") {
            val steps = steps(trail)
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = if (until == 3) listOf("west_north", "west_south", "west_east").indexOf(trail).coerceAtLeast(0) else 0
            })
            val player = hunter()
            player.use(steps.first().tileList("clues").first(), "Inspect")
            assertEquals("${trail}_1", player["jadinko_trail", ""])
            for (step in steps.drop(1).dropLast(1)) {
                for (tile in step.tileList("clues")) {
                    clue(tile)
                }
                player.use(step.tileList("clues").first(), "Inspect")
                assertEquals(step.rowId, player["jadinko_trail", ""])
                for ((index, track) in (step.stringListOrNull("tracks") ?: emptyList()).withIndex()) {
                    assertEquals(step.intList("values")[index], player[track, 0], track)
                }
            }

            player.use(steps.last().tileList("clues").first(), "Attack")

            assertEquals(1, player.inventory.count("shadow_vine"))
            assertEquals(emptyList(), tracks(player))
            assertFalse(player.contains("jadinko_trail"))
        }
    }

    @TestFactory
    fun `Catch every hidden jadinko`() = setups.map { (species, setup) ->
        dynamicTest("Catch $species") {
            val (vine, xp) = setup
            val player = hunter(species)
            player.use(Tile(2963, 2900), "Inspect")
            // Go straight to the last clue
            player.use(Tile(2953, 2888), "Inspect")
            assertEquals(1, player["jadinko_track_9", 0])
            player.use(Tile(2953, 2898), "Attack")

            assertEquals(1, player.inventory.count(vine))
            assertEquals(xp, player.experience.get(Skill.Hunter))
            assertTrue(player.containsVarbit("jadinkos_caught", species))
            assertTrue(player.containsMessage("You manage to noose a $species jadinko hiding in the bush. You pull a ${vine.replace('_', ' ')} from it."))
        }
    }

    @Test
    fun `Nothing to track without attracting a hidden jadinko`() {
        val player = createPlayer(Tile(2955, 2895))
        player.levels.set(Skill.Hunter, 99)

        player.use(Tile(2963, 2900), "Inspect")

        assertTrue(player.containsMessage("Nothing seems out of place here."))
        assertFalse(player.contains("jadinko_trail"))
    }

    @Test
    fun `Plants off the trail have no tracks`() {
        val player = hunter()
        player.use(Tile(2963, 2900), "Inspect")
        player.use(Tile(2956, 2888), "Inspect")

        assertTrue(player.containsMessage("Nothing seems out of place here."))
        assertEquals("east_1", player["jadinko_trail", ""])
    }

    @Test
    fun `Attacking the wrong bush or too early finds nothing`() {
        val player = hunter()
        player.use(Tile(2963, 2900), "Inspect")
        player.use(Tile(2953, 2898), "Attack")
        player.use(Tile(2962, 2900), "Attack")

        assertEquals(0, player.inventory.count("shadow_vine"))
        assertEquals("east_1", player["jadinko_trail", ""])
    }

    @Test
    fun `A jadinko can escape`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = hunter()
        player.levels.set(Skill.Hunter, 80)
        player.use(Tile(2963, 2900), "Inspect")
        player.use(Tile(2953, 2888), "Inspect")
        player.use(Tile(2953, 2898), "Attack")

        assertTrue(player.containsMessage("A creature runs out of the bush before you can catch it."))
        assertEquals(0, player.inventory.count("shadow_vine"))
        assertEquals(emptyList(), tracks(player))
    }

    @Test
    fun `A noose wand is needed`() {
        val player = hunter()
        player.inventory.remove("noose_wand")
        player.use(Tile(2963, 2900), "Inspect")
        player.use(Tile(2953, 2888), "Inspect")
        player.use(Tile(2953, 2898), "Attack")

        assertEquals(0.0, player.experience.get(Skill.Hunter))
    }

    @Test
    fun `Hunter level is needed to follow tracks`() {
        val player = hunter()
        player.levels.set(Skill.Hunter, 70)

        player.use(Tile(2963, 2900), "Inspect")

        assertFalse(player.contains("jadinko_trail"))
    }

    @Test
    fun `Hunter level is needed for what is hiding at the end of the trail`() {
        val player = hunter()
        player.levels.set(Skill.Hunter, 71)
        player.use(Tile(2963, 2900), "Inspect")
        player.use(Tile(2953, 2888), "Inspect")
        // Needs level 78
        setups.getValue("diseased").third(player)

        player.use(Tile(2953, 2898), "Attack")

        assertEquals(0, player.inventory.count("corrupt_vine"))
        assertEquals(0.0, player.experience.get(Skill.Hunter))
        assertTrue(player.contains("jadinko_trail"))
    }
}

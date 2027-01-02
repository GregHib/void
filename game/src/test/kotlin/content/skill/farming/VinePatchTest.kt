package content.skill.farming

import FakeRandom
import WorldTest
import containsMessage
import dialogueOption
import itemOnObject
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VinePatchTest : WorldTest() {

    private val flower = "farming_vine_flower_patch_herblore_habitat"
    private val herb = "farming_vine_herb_patch_herblore_habitat"
    private val island = "farming_vine_herb_patch_herblore_habitat_island"
    private val bush = "farming_vine_bush_patch_herblore_habitat"
    private val tree = "farming_fruit_tree_patch_herblore_habitat"

    private val tiles = mapOf(
        flower to Tile(2957, 2911),
        herb to Tile(2956, 2906),
        island to Tile(2977, 2912),
        bush to Tile(2947, 2905),
        tree to Tile(2946, 2912),
    )

    private fun patch(id: String) = GameObjects.find(tiles.getValue(id), id)

    private fun stand(id: String) = tiles.getValue(id).add(2, 0)

    private fun grow(player: world.gregs.voidps.engine.entity.character.player.Player, minutes: Int, times: Int) {
        val farming = scripts.filterIsInstance<Farming>().first()
        repeat(times) {
            farming.grow(player, minutes)
        }
    }

    @BeforeEach
    fun setup() {
        // Never disease
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
    }

    @TestFactory
    fun `Rake every habitat patch`() = tiles.keys.map { id ->
        dynamicTest("Rake $id") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val player = createPlayer(stand(id))
            player.inventory.add("rake")

            player.objectOption(patch(id), "Rake")
            tick(12)

            assertEquals("weeds_0", player[id, "empty"])
            assertEquals(3, player.inventory.count("weeds"))
        }
    }

    private data class Crop(val patch: String, val seed: String, val crop: String, val level: Int, val xp: Double, val stages: Int, val minutes: Int, val grown: String)

    @TestFactory
    fun `Plant and grow every vine crop`() = listOf(
        Crop(flower, "red_blossom_seed", "red_blossom", 54, 52.0, 4, 5, "red_blossom_4"),
        Crop(flower, "blue_blossom_seed", "blue_blossom", 54, 52.0, 4, 5, "blue_blossom_4"),
        Crop(flower, "green_blossom_seed", "green_blossom", 54, 52.0, 4, 5, "green_blossom_4"),
        Crop(herb, "erzille_seed", "erzille", 58, 87.0, 4, 20, "erzille_life1"),
        Crop(island, "argway_seed", "argway", 65, 110.0, 4, 20, "argway_life1"),
        Crop(herb, "ugune_seed", "ugune", 70, 135.0, 4, 20, "ugune_life1"),
        Crop(island, "shengo_seed", "shengo", 76, 140.5, 4, 20, "shengo_life1"),
        Crop(herb, "samaden_seed", "samaden", 80, 170.0, 4, 20, "samaden_life1"),
        Crop(bush, "lergberry_seed", "lergberry", 61, 145.5, 6, 20, "lergberry_claim"),
        Crop(bush, "kalferberry_seed", "kalferberry", 77, 220.2, 6, 20, "kalferberry_claim"),
    ).map { crop ->
        dynamicTest("Grow ${crop.crop}") {
            val player = createPlayer(stand(crop.patch))
            player.inventory.add(crop.seed)
            player.inventory.add("seed_dibber")
            player.levels.set(Skill.Farming, crop.level)
            player[crop.patch] = "weeds_0"

            player.itemOnObject(patch(crop.patch), 0)
            tick(10)

            assertEquals("${crop.crop}_0", player[crop.patch, "empty"])
            assertEquals(crop.xp, player.experience.get(Skill.Farming))
            grow(player, crop.minutes, crop.stages - 1)
            assertEquals("${crop.crop}_${crop.stages - 1}", player[crop.patch, "empty"])
            grow(player, crop.minutes, 1)
            assertEquals(crop.grown, player[crop.patch, "empty"])
        }
    }

    @Test
    fun `Normal seeds can't be planted in vine patches`() {
        val player = createPlayer(stand(flower))
        player.inventory.add("marigold_seed")
        player.inventory.add("seed_dibber")
        player.levels.set(Skill.Farming, 99)
        player[flower] = "weeds_0"

        player.itemOnObject(patch(flower), 0)
        tick(10)

        assertEquals("weeds_0", player[flower, "empty"])
        assertEquals(1, player.inventory.count("marigold_seed"))
    }

    @TestFactory
    fun `Harvest vine crops`() = listOf(
        listOf(flower, "red_blossom_4", "red_vine_blossom", 1, 255.0),
        listOf(flower, "green_blossom_4", "green_vine_blossom", 1, 255.0),
        listOf(herb, "samaden_life1", "grimy_samaden", 3, 570.0),
        listOf(island, "erzille_life1", "grimy_erzille", 3, 261.0),
    ).map { (id, state, item, amount, xp) ->
        dynamicTest("Pick $state") {
            val player = createPlayer(stand(id as String))
            player.inventory.add("spade")
            player.levels.set(Skill.Farming, 1)
            player[id] = state

            player.objectOption(patch(id), "Pick")
            tickIf { player[id, "empty"] != "weeds_0" }

            assertEquals(amount, player.inventory.count(item as String))
            assertEquals(xp, player.experience.get(Skill.Farming))
        }
    }

    @Test
    fun `Picked bush stays and grows its berries back`() {
        val player = createPlayer(stand(bush))
        player[bush] = "lergberry_claim"
        player.objectOption(patch(bush), "Check-health")
        tick(5)
        assertEquals("lergberry_life1", player[bush, "empty"])
        assertEquals(236.3, player.experience.get(Skill.Farming))

        player.objectOption(patch(bush), "Pick-from")
        tick(20)

        assertEquals(4, player.inventory.count("lergberries"))
        assertEquals("lergberry_life5", player[bush, "empty"])
        assertEquals("lergberry_bush_fullygrown", patch(bush).def(player).stringId)
        grow(player, 20, 1)
        assertEquals("lergberry_life4", player[bush, "empty"])
        assertEquals("lergberry_bush_berry_1", patch(bush).def(player).stringId)
        grow(player, 20, 10)
        assertEquals("lergberry_life1", player[bush, "empty"])
        assertEquals("lergberry_bush_berry_4", patch(bush).def(player).stringId)
    }

    @Test
    fun `Every patch state shows the object it is named after`() {
        val player = createPlayer(stand(flower))
        val expected = listOf(
            Triple(flower, "red_blossom_watered_2", "red_blossom_2_watered"),
            Triple(flower, "blue_blossom_diseased_3", "blue_blossom_3_diseased"),
            Triple(flower, "green_blossom_dead_4", "green_blossom_4_dead"),
            Triple(herb, "samaden_diseased_1", "vine_herb_1_diseased"),
            Triple(herb, "herb_dead_3", "vine_herb_3_dead"),
            Triple(island, "shengo_life3", "vine_herb_fullygrown"),
            Triple(bush, "kalferberry_dead_6", "kalferberry_bush_fullygrown_dead"),
            Triple(bush, "kalferberry_diseased_1", "kalferberry_bush_1_diseased"),
            Triple(bush, "kalferberry_claim", "kalferberry_bush_claim_xp"),
            Triple(tree, "banana_claim", "banana_tree_claim_xp"),
        )
        for ((id, value, obj) in expected) {
            player[id] = value
            assertEquals(obj, patch(id).def(player).stringId, value)
        }
    }

    @TestFactory
    fun `Vine crops sicken and die`() = listOf(
        listOf(flower, "red_blossom_1", "red_blossom_diseased_1", "red_blossom_dead_1", 5),
        listOf(herb, "erzille_2", "erzille_diseased_2", "herb_dead_2", 20),
        listOf(island, "samaden_3", "samaden_diseased_3", "herb_dead_3", 20),
        listOf(bush, "kalferberry_5", "kalferberry_diseased_5", "kalferberry_dead_5", 20),
    ).map { (id, healthy, diseased, dead, minutes) ->
        dynamicTest("Kill $healthy") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val player = createPlayer(stand(id as String))
            player[id] = healthy as String
            grow(player, minutes as Int, 1)
            assertEquals(diseased, player[id, "empty"])
            grow(player, minutes, 1)
            assertEquals(dead, player[id, "empty"])
        }
    }

    @Test
    fun `Water a vine flower`() {
        val player = createPlayer(stand(flower))
        player.inventory.add("watering_can_8")
        player[flower] = "red_blossom_1"

        player.itemOnObject(patch(flower), 0)
        tick(5)

        assertEquals("red_blossom_watered_1", player[flower, "empty"])
        grow(player, 5, 1)
        assertEquals("red_blossom_2", player[flower, "empty"])
    }

    @TestFactory
    fun `Sick and dead flowers can't be watered`() = listOf("red_blossom_diseased_1", "red_blossom_dead_1").map { value ->
        dynamicTest("Water $value") {
            val player = createPlayer(stand(flower))
            player.inventory.add("watering_can_8")
            player[flower] = value

            player.itemOnObject(patch(flower), 0)
            tick(5)

            assertEquals(value, player[flower, "empty"])
            assertEquals(1, player.inventory.count("watering_can_8"))
            assertTrue(player.containsMessage("Water isn't going to cure that!"))
        }
    }

    @Test
    fun `Vine herbs don't need watering`() {
        val player = createPlayer(stand(herb))
        player.inventory.add("watering_can_8")
        player[herb] = "erzille_1"

        player.itemOnObject(patch(herb), 0)
        tick(5)

        assertEquals("erzille_1", player[herb, "empty"])
        assertTrue(player.containsMessage("doesn't need watering"))
    }

    @Test
    fun `Cure a diseased bush by pruning it`() {
        val player = createPlayer(stand(bush))
        player.inventory.add("secateurs")
        player[bush] = "lergberry_diseased_2"

        player.itemOnObject(patch(bush), 0)
        tick(10)

        assertEquals("lergberry_2", player[bush, "empty"])
    }

    @TestFactory
    fun `Dig up a living crop`() = listOf(
        flower to "red_blossom_2",
        bush to "lergberry_life5",
        bush to "kalferberry_3",
        herb to "samaden_1",
        tree to "apple_2",
    ).map { (id, state) ->
        dynamicTest("Dig up $state") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val player = createPlayer(stand(id))
            player.levels.set(Skill.Farming, 99)
            player.inventory.add("spade")
            player[id] = state

            player.itemOnObject(patch(id), 0)
            tick(4)
            assertEquals(state, player[id, "empty"])
            player.dialogueOption(1)
            tick(10)

            assertEquals("weeds_0", player[id, "empty"])
        }
    }

    @Test
    fun `Inspect a growing bush`() {
        val player = createPlayer(stand(bush))
        player[bush] = "lergberry_2"

        player.objectOption(patch(bush), "Inspect")
        tick(2)

        assertTrue(player.containsMessage("at state 3/7"))
    }

    @Test
    fun `Pungent vines make supercompost`() {
        val player = createPlayer(Tile(2959, 2908))
        player.inventory.add("pungent_vine", 15)
        val bin = GameObjects.find(Tile(2960, 2908), "farming_compost_bin_herblore_habitat")

        player.itemOnObject(bin, 0)
        tick(40)

        assertEquals("supercompostable_15", player["compost_bin_herblore_habitat", "empty"])
    }
}

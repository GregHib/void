package content.skill.farming

import FakeRandom
import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals

class FlowerPatchTest : WorldTest() {

    @BeforeEach
    fun setup() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until
        })
    }

    @TestFactory
    fun `Rake farming patch`() = listOf(
        Tile(3054, 3306) to "farming_flower_patch_falador",
        Tile(2809, 3462) to "farming_flower_patch_catherby",
        Tile(2666, 3373) to "farming_flower_patch_ardougne",
        Tile(3601, 3524) to "farming_flower_patch_morytania",
    ).map { (tile, id) ->
        dynamicTest("Rake patch at $id") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val player = createPlayer(tile)
            player.inventory.add("rake")
            val patch = GameObjects.find(tile.addY(1), id)

            player.objectOption(patch, "Rake")
            tick(10)

            assertEquals(3, player.inventory.count("weeds"))
            assertEquals(24.0, player.experience.get(Skill.Farming))
            assertEquals("weeds_0", player[id, "empty"])
        }
    }

    @TestFactory
    fun `Grow farming patch`() = listOf(
        Triple(Item("marigold_seed"), "marigold", 4),
        Triple(Item("rosemary_seed"), "rosemary", 4),
        Triple(Item("nasturtium_seed"), "nasturtium", 4),
        Triple(Item("woad_seed"), "woad", 4),
        Triple(Item("limpwurt_seed"), "limpwurt", 4),
        Triple(Item("scarecrow"), "scarecrow", 3),
        Triple(Item("white_lily_seed"), "lilly", 4),
    ).map { (seed, id, count) ->
        dynamicTest("Grow $id patch for $count stages") {
            val tile = Tile(3054, 3306)
            val player = createPlayer(tile)
            player.inventory.add(seed.id, seed.amount)
            player.inventory.add("seed_dibber")
            player.levels.set(Skill.Farming, 99)
            player["farming_flower_patch_falador"] = "weeds_0"
            val patch = GameObjects.find(tile.addY(1), "farming_flower_patch_falador")

            player.itemOnObject(patch, 0)
            tick(10)
            assertEquals("${id}_0", player["farming_flower_patch_falador", "empty"])
            val farming = scripts.filterIsInstance<Farming>().first()
            // Grow one more than expected
            for (i in 0..count) {
                farming.grow(player, i * 5)
            }

            assertEquals("${id}_$count", player["farming_flower_patch_falador", "empty"])
        }
    }

    @Test
    fun `Inspect every flower crop growth state`() {
        val crops = mapOf(
            "marigold" to 4,
            "rosemary" to 4,
            "nasturtium" to 4,
            "woad" to 4,
            "limpwurt" to 4,
            "scarecrow" to 3,
            "lilly" to 4,
        )
        val variable = "farming_flower_patch_falador"
        val patch = GameObjects.find(Tile(3054, 3307), variable)

        for ((crop, maximumStage) in crops) {
            for (stage in 0..maximumStage) {
                val player = createPlayer(Tile(3054, 3306))
                player[variable] = "${crop}_$stage"
                player.objectOption(patch, "Inspect")
                tick()

                if (stage == maximumStage && crop != "scarecrow") {
                    assertTrue(
                        player.containsMessage("fully grown"),
                        "$crop stage $stage was not reported as fully grown",
                    )
                    assertTrue(patch.def(player).stringId.endsWith("_fullygrown"))
                } else {
                    assertTrue(
                        player.containsMessage("at state ${stage + 1}/${maximumStage + 1}"),
                        "$crop stage $stage reported the wrong growth state",
                    )
                    assertTrue(!patch.def(player).stringId.endsWith("_fullygrown"))
                }
            }

            if (crop != "scarecrow" && crop != "lilly") {
                for (stage in 0..3) {
                    val player = createPlayer(Tile(3054, 3306))
                    player[variable] = "${crop}_watered_$stage"
                    player.objectOption(patch, "Inspect")
                    tick()

                    assertTrue(
                        player.containsMessage("at state ${stage + 1}/5"),
                        "$crop watered stage $stage reported the wrong growth state",
                    )
                    assertTrue(!patch.def(player).stringId.endsWith("_fullygrown"))
                }
            }
        }
    }

    @Test
    fun `Fully grown flower does not become diseased`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val tile = Tile(3054, 3306)
        val player = createPlayer(tile)
        player.levels.set(Skill.Farming, 99)
        player["farming_flower_patch_falador"] = "marigold_4"
        val patch = GameObjects.find(tile.addY(1), "farming_flower_patch_falador")

        assertEquals("marigold_fullygrown", patch.def(player).stringId)

        scripts.filterIsInstance<Farming>().first().grow(player, 5)

        assertEquals("marigold_4", player["farming_flower_patch_falador", "empty"])
    }

    @Test
    fun `Bush seed can't be planted in a flower patch`() {
        val tile = Tile(3054, 3306)
        val player = createPlayer(tile)
        player.inventory.add("whiteberry_seed")
        player.inventory.add("seed_dibber")
        player.levels.set(Skill.Farming, 99)
        player["farming_flower_patch_falador"] = "weeds_0"
        val patch = GameObjects.find(tile.addY(1), "farming_flower_patch_falador")

        player.itemOnObject(patch, 0)
        tick(10)

        assertEquals("weeds_0", player["farming_flower_patch_falador", "empty"])
        assertEquals(1, player.inventory.count("whiteberry_seed"))
    }

    @Test
    fun `Invalid patch value is repaired on spawn`() {
        val player = createPlayer(Tile(2809, 3462))
        player["farming_flower_patch_catherby"] = "whiteberry_watered_0"

        Spawn.player(player)
        tick(1)

        assertEquals("empty", player["farming_flower_patch_catherby", "empty"])
    }

    @TestFactory
    fun `Disease farming patch and die`() = listOf(
        "marigold",
        "rosemary",
        "nasturtium",
        "woad",
        "limpwurt",
        "white_lily",
    ).map { id ->
        dynamicTest("Diseased $id dies") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val tile = Tile(3054, 3306)
            val player = createPlayer(tile)
            player.levels.set(Skill.Farming, 99)
            player["farming_flower_patch_falador"] = "${id}_1"

            val farming = scripts.filterIsInstance<Farming>().first()
            farming.grow(player, 5)
            assertEquals("${id}_diseased_1", player["farming_flower_patch_falador", "empty"])
            farming.grow(player, 5)
            assertEquals("${id}_dead_1", player["farming_flower_patch_falador", "empty"])
        }
    }

    @TestFactory
    fun `Harvest farming patch`() = listOf(
        Triple("marigold", Item("marigolds"), 4),
        Triple("rosemary", Item("rosemary"), 4),
        Triple("nasturtium", Item("nasturtiums"), 4),
        Triple("woad", Item("woad_leaf"), 4),
        Triple("limpwurt", Item("limpwurt_root"), 4),
        Triple("lilly", Item("ashes"), 4),
    ).map { (id, item, count) ->
        dynamicTest("Pick $id patch") {
            val tile = Tile(3054, 3306)
            val player = createPlayer(tile)
            player.inventory.add("spade")
            player.levels.set(Skill.Farming, 99)
            player["farming_flower_patch_falador"] = "${id}_$count"
            val patch = GameObjects.find(tile.addY(1), "farming_flower_patch_falador")

            player.objectOption(patch, "Pick")
            tickIf { player["farming_flower_patch_falador", "empty"] != "weeds_0" }

            assertEquals(item.amount, player.inventory.count(item.id))
            assertTrue(player.experience.get(Skill.Farming) > 0)
            assertEquals("weeds_0", player["farming_flower_patch_falador", "empty"])
        }
    }

    @TestFactory
    fun `Patches which can't be watered`() = listOf(
        "marigold_diseased_2" to "Water isn't going to cure that!",
        "marigold_dead_2" to "Water isn't going to cure that!",
        "limpwurt_dead_4" to "Water isn't going to cure that!",
        "lilly_0" to "This patch doesn't need watering.",
        "scarecrow_0" to "This patch doesn't need watering.",
    ).map { (value, message) ->
        dynamicTest("Water $value") {
            val tile = Tile(3054, 3306)
            val player = createPlayer(tile)
            player.inventory.add("watering_can_8")
            player["farming_flower_patch_falador"] = value
            val patch = GameObjects.find(tile.addY(1), "farming_flower_patch_falador")

            player.itemOnObject(patch, 0)
            tick(3)

            assertTrue(player.containsMessage(message))
            assertEquals(1, player.inventory.count("watering_can_8"))
            assertEquals(value, player["farming_flower_patch_falador", "empty"])
        }
    }
}

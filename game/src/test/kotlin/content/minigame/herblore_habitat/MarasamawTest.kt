package content.minigame.herblore_habitat

import FakeRandom
import WorldTest
import containsMessage
import itemOnObject
import itemOption
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarasamawTest : WorldTest() {

    private val start = Tile(2961, 2922)

    private val slots = mapOf(
        "common" to "common_jadinko_kharazi_jungle",
        "amphibious_draconic" to "draconic_jadinko_kharazi_jungle",
        "aquatic_igneous" to "igneous_jadinko_kharazi_jungle",
        "carrion_cannibal" to "cannibal_jadinko_kharazi_jungle",
        "god" to "zamorak_jadinko_kharazi_jungle",
    )

    /**
     * Only one jadinko is left so nothing else can spring the trap
     */
    private fun jadinko(id: String): NPC {
        for (npc in NPCs.filter { it.id.contains("jadinko") }) {
            NPCs.remove(npc)
        }
        tick()
        return createNPC(id, start.addY(3))
    }

    private fun hunter(): Player {
        val player = createPlayer(start)
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("marasamaw_plant")
        return player
    }

    private fun trap(tile: Tile): GameObject? = GameObjects.at(tile).firstOrNull { it.id.startsWith("marasamaw_plant") }

    @TestFactory
    fun `Trap every jadinko`() = Tables.get("jadinkos").rows().filter { !it.bool("tracked") }.map { row ->
        dynamicTest("Trap ${row.rowId}") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
                override fun nextInt(from: Int, until: Int) = until - 1
            })
            val npc = jadinko(slots.getValue(row.string("group")))
            val player = hunter()
            player.itemOption("Lay", "marasamaw_plant")
            tick(4)
            player["jadinko_${row.string("group")}_1"] = row.int("value")

            tickIf(limit = 60) { trap(start)?.id != "marasamaw_plant_${row.rowId}" }
            assertEquals(0, player["jadinko_${row.string("group")}_1", 0])
            assertFalse(npc.hide)
            assertFalse(npc.contains("lured"))
            tick()
            assertEquals(start.addY(3), npc.tile)

            player.objectOption(trap(start)!!, "Check")
            tick(5)

            assertEquals(1, player.inventory.count("marasamaw_plant"))
            assertEquals(1, player.inventory.count(row.item("vine")))
            assertEquals(row.int("xp") / 10.0, player.experience.get(Skill.Hunter))
            assertTrue(player.containsVarbit("jadinkos_caught", row.rowId))
            assertTrue(player.containsMessage("You empty the marasamaw plant trap."))
            assertTrue(player.containsMessage(if (row.rowId.first() in "ai") "You've caught an ${row.rowId} jadinko." else "You've caught a "))
            assertEquals(0, player["trap_count", 0])
            assertNull(trap(start))
        }
    }

    @Test
    fun `A trap ignores jadinkos its owner hasn't attracted`() {
        val npc = jadinko("common_jadinko_kharazi_jungle")
        val player = hunter()
        val other = createPlayer(start.addX(3))
        other["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
        assertEquals("common_jadinko", npc.def(other).stringId)

        player.itemOption("Lay", "marasamaw_plant")
        tick(40)

        assertEquals("marasamaw_plant", trap(start)?.id)
    }

    @Test
    fun `Catching a jadinko only hides it from the hunter`() {
        val npc = jadinko("common_jadinko_kharazi_jungle")
        val player = hunter()
        val other = createPlayer(start.addX(3))
        player["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
        other["farming_vine_flower_patch_herblore_habitat"] = "blue_blossom_1"
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })

        player.itemOption("Lay", "marasamaw_plant")
        tickIf(limit = 80) { trap(start)?.id != "marasamaw_plant_common" }

        assertEquals(0, player["jadinko_common_1", 0])
        assertEquals("common_jadinko", npc.def(other).stringId)
        tick(10)
        assertEquals("common_jadinko", npc.def(player).stringId)
    }

    @Test
    fun `Failed trap wilts and can be picked up`() {
        jadinko("common_jadinko_kharazi_jungle")
        val player = hunter()
        player.levels.set(Skill.Hunter, 70)
        player["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
            override fun nextInt(from: Int, until: Int) = until - 1
        })

        player.itemOption("Lay", "marasamaw_plant")
        tickIf(limit = 80) { trap(start)?.id != "marasamaw_plant_wilted_common" }
        player.objectOption(trap(start)!!, "Pick")
        tick(5)

        assertEquals(1, player.inventory.count("marasamaw_plant"))
        assertEquals(0.0, player.experience.get(Skill.Hunter))
    }

    @Test
    fun `Abandoned trap wilts`() {
        for (npc in NPCs.filter { it.id.contains("jadinko") }) {
            NPCs.remove(npc)
        }
        val player = hunter()
        player.itemOption("Lay", "marasamaw_plant")
        tick(4)
        player.tile = Tile(2955, 2935)
        tick(110)

        assertTrue(player.containsMessage("The marasamaw plant trap has wilted."))
        assertNull(trap(start))
        assertEquals("marasamaw_plant", FloorItems.at(start).first().id)
    }

    @Test
    fun `Bait and smoke a trap`() {
        jadinko("common_jadinko_kharazi_jungle")
        val player = hunter()
        player.inventory.add("withered_vine", 2)
        player.inventory.add("lit_torch")
        player.itemOption("Lay", "marasamaw_plant")
        tick(4)

        player.itemOnObject(trap(start)!!, player.inventory.indexOf("withered_vine"))
        tick(3)
        player.itemOnObject(trap(start)!!, player.inventory.indexOf("lit_torch"))
        tick(3)

        val npc = NPCs.find(start, "marasamaw_trap_npc")
        assertEquals("withered_vine", npc["bait", ""])
        assertTrue(npc["smoked", false])
        assertEquals(1, player.inventory.count("withered_vine"))

        player.objectOption(trap(start)!!, "Pick")
        tick(5)
        assertEquals(2, player.inventory.count("withered_vine"))
    }

    @Test
    fun `Traps only grow in the habitat`() {
        val player = createPlayer(Tile(3221, 3218))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("marasamaw_plant")

        player.itemOption("Lay", "marasamaw_plant")
        tick(5)

        assertTrue(player.containsMessage("You can't lay a trap here."))
        assertNotNull(player.inventory.items.firstOrNull { it.id == "marasamaw_plant" })
    }

    @Test
    fun `Find a seed in a trap`() {
        setRandom(FakeRandom())
        val player = hunter()
        jadinko("common_jadinko_kharazi_jungle")
        player["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
        player.itemOption("Lay", "marasamaw_plant")
        tickIf(limit = 60) { trap(start)?.id != "marasamaw_plant_common" }
        player.objectOption(trap(start)!!, "Check")
        tick(5)

        assertEquals(1, player.inventory.count("red_blossom_seed"))
        assertNotNull(player.dialogue)
    }

    @Test
    fun `Every jadinko drops the seeds it should`() {
        setRandom(Random(1))
        val expected = mapOf(
            "igneous" to setOf("lergberry_seed", "kalferberry_seed"),
            "cannibal" to setOf("lergberry_seed", "kalferberry_seed"),
            "aquatic" to setOf("red_blossom_seed", "blue_blossom_seed", "green_blossom_seed"),
            "amphibious" to setOf("apple_tree_seed", "banana_tree_seed", "orange_tree_seed"),
            "carrion" to setOf("erzille_seed", "argway_seed", "ugune_seed", "shengo_seed", "samaden_seed"),
            "draconic" to setOf("erzille_seed", "argway_seed", "ugune_seed", "shengo_seed", "samaden_seed"),
        )
        val drops = scripts.filterIsInstance<Marasamaw>().first().drops
        for ((species, seeds) in expected) {
            val rolled = (0 until 20_000).flatMap { drops.getValue(Tables.string("jadinkos.$species.seeds")).roll() }.map { it.id }.filter { it != "nothing" && it.isNotEmpty() }
            assertEquals(seeds, rolled.toSet(), species)
        }
        // Seeds are shown as a pile when found
        for (row in Tables.get("jadinkos").rows()) {
            for (drop in drops.getValue(row.string("seeds")).drops) {
                val seed = (drop as ItemDrop).id
                assertTrue(ItemDefinitions.contains("${seed}_5"), seed)
            }
        }
    }
}

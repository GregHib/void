package content.minigame.herblore_habitat

import WorldTest
import containsMessage
import interfaceOption
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.sendScript
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JadinkoAttractionTest : WorldTest() {

    private val flower = "farming_vine_flower_patch_herblore_habitat"
    private val bush = "farming_vine_bush_patch_herblore_habitat"
    private val tree = "farming_fruit_tree_patch_herblore_habitat"

    private fun attracted(player: Player) = Tables.get("jadinkos").rows().map { it.rowId }.filter { player.containsVarbit("jadinkos_attracted", it) }.toSet()

    private data class Setup(val species: String, val flower: String?, val feature: String, val bush: String?, val tree: String?, val juju: Boolean, val message: String?)

    private val setups = listOf(
        Setup("common", "green", "none", null, null, false, null),
        Setup("shadow", "red", "abandoned_house", null, null, false, "You've attracted shadow jadinkos to the area."),
        Setup("igneous", "blue", "thermal_vent", "lergberry", "orange", false, null),
        Setup("cannibal", "green", "tall_grass", "kalferberry", null, true, null),
        Setup("aquatic", "red", "pond", "kalferberry", "apple", true, null),
        Setup("amphibious", "blue", "pond", "lergberry", null, false, null),
        Setup("carrion", "green", "boneyard", "kalferberry", null, false, null),
        Setup("diseased", null, "boneyard", null, "banana", false, "You've attracted diseased jadinkos to the area."),
        Setup("camouflaged", "blue", "standing_stones", "lergberry", null, true, "You've attracted camouflaged jadinkos to the area."),
        Setup("draconic", "red", "dark_pit", "lergberry", null, true, null),
    )

    private fun apply(player: Player, setup: Setup) {
        if (setup.juju) {
            player["juju_hunter"] = 10
        }
        setup.bush?.let { player[bush] = "${it}_1" }
        setup.tree?.let { player[tree] = "${it}_1" }
        setup.flower?.let { player[flower] = "${it}_blossom_0" }
        player["habitat_feature"] = setup.feature
    }

    @TestFactory
    fun `Attract every jadinko`() = setups.map { setup ->
        dynamicTest("Attract ${setup.species}") {
            val player = createPlayer(Tile(2955, 2908))
            // Keep the god jadinkos out of it
            for (god in listOf("saradomin", "guthix", "zamorak")) {
                player["jadinko_${god}_bush"] = "unknown"
            }
            apply(player, setup)

            val expected = setOfNotNull(setup.species, if (setup.flower != null) "common" else null)
            assertEquals(expected, attracted(player))
            assertEquals(1, player["jadinko_known_${setup.species}", 0])
            assertEquals(0, player["jadinko_known_shadow", 0] - if (setup.species == "shadow") 1 else 0)
            if (setup.message != null) {
                assertTrue(player.containsMessage(setup.message))
            } else {
                assertFalse(player.containsMessage("You've attracted"))
            }

            if (setup.juju) {
                player.clear("juju_hunter")
                assertFalse(setup.species in attracted(player))
            }
        }
    }

    @Test
    fun `Spawns appear as the species which is attracted`() {
        val player = createPlayer(Tile(2955, 2908))
        val spawn = createNPC("draconic_jadinko_kharazi_jungle", Tile(2950, 2928))

        apply(player, setups.first { it.species == "amphibious" })
        assertEquals("amphibious_jadinko", spawn.def(player).stringId)

        player["juju_hunter"] = 10
        player[flower] = "red_blossom_1"
        player["habitat_feature"] = "dark_pit"
        assertEquals("draconic_jadinko", spawn.def(player).stringId)

        player["habitat_feature"] = "none"
        assertEquals(0, player["jadinko_amphibious_draconic_1", 0])
    }

    @Test
    fun `Each player only sees their own jadinkos`() {
        val first = createPlayer(Tile(2955, 2908))
        val second = createPlayer(Tile(2956, 2908))
        apply(first, setups.first { it.species == "igneous" })
        val spawn = createNPC("igneous_jadinko_kharazi_jungle", Tile(2948, 2897))

        assertEquals("igneous_jadinko", spawn.def(first).stringId)
        assertEquals(0, second["jadinko_aquatic_igneous_1", 0])
    }

    @Test
    fun `Diseased, dead and missing plants attract nothing`() {
        val player = createPlayer(Tile(2955, 2908))
        for (value in listOf("red_blossom_diseased_1", "red_blossom_dead_2", "weeds_0")) {
            player[flower] = "red_blossom_1"
            assertEquals(setOf("common"), attracted(player))
            player[flower] = value
            assertEquals(emptySet(), attracted(player))
        }
    }

    @Test
    fun `Growing doesn't announce a jadinko again`() {
        val player = createPlayer(Tile(2955, 2908))
        player["habitat_feature"] = "abandoned_house"
        player[flower] = "red_blossom_0"
        player.clear("messages")

        player[flower] = "red_blossom_1"

        assertFalse(player.containsMessage("You've attracted"))
    }

    @Test
    fun `Watering the flower dilutes the juju potion`() {
        val player = createPlayer(Tile(2955, 2908))
        apply(player, setups.first { it.species == "draconic" })

        player[flower] = "red_blossom_watered_0"
        assertEquals(setOf("common"), attracted(player))

        player[flower] = "red_blossom_1"
        assertTrue("draconic" in attracted(player))
    }

    @Test
    fun `Warded jadinkos stay away`() {
        val player = createPlayer(Tile(2955, 2908))
        player["jadinko_ward"] = "common"
        player[flower] = "red_blossom_0"
        assertEquals(emptySet(), attracted(player))

        player.clear("jadinko_ward")
        assertEquals(setOf("common"), attracted(player))
    }

    @Test
    fun `God jadinkos need their weekly tastes met`() {
        val player = createPlayer(Tile(2955, 2908))
        player["jadinko_zamorak_flower"] = "blue"
        player["jadinko_zamorak_feature"] = "pond"
        player["jadinko_zamorak_bush"] = "none"
        player["jadinko_zamorak_tree"] = "banana"
        player["juju_hunter"] = 10
        player[flower] = "blue_blossom_2"
        assertTrue(player.containsMessage("You have met 2 of the requirements to attract a Zamorak jadinko."))
        player[tree] = "banana_2"
        assertTrue(player.containsMessage("You have met 3 of the requirements to attract a Zamorak jadinko."))
        assertFalse("zamorak" in attracted(player))
        tick()
        val visitor = NPCs.first { it.id == "god_jadinko_visitor" }
        assertEquals("zamorak_jadinko", visitor.def(player).stringId)
        tick(15)
        assertEquals(0, player["jadinko_god_visitor", 0])
        assertNull(NPCs.firstOrNull { it.id == "god_jadinko_visitor" })

        player["habitat_feature"] = "pond"

        assertTrue("zamorak" in attracted(player))
        assertTrue(player.containsMessage("You've attracted some Zamorak jadinkos to the nearby island."))
        assertEquals("zamorak_jadinko", createNPC("zamorak_jadinko_kharazi_jungle", Tile(2971, 2905)).def(player).stringId)
    }

    @Test
    fun `Tastes and catches change with the week`() {
        val player = createPlayer(Tile(2955, 2908))
        player.updateJadinkoWeek()
        for (god in listOf("saradomin", "guthix", "zamorak")) {
            assertTrue(player["jadinko_${god}_feature", ""].isNotEmpty())
            assertTrue(player["jadinko_${god}_bush", ""].isNotEmpty())
            assertTrue(player["jadinko_${god}_tree", ""].isNotEmpty())
        }
        player.addVarbit("jadinkos_caught", "common")
        player["jadinko_reward_claimed"] = true

        player.updateJadinkoWeek()
        assertTrue(player.containsVarbit("jadinkos_caught", "common"))

        player["jadinko_week"] = 5
        player.updateJadinkoWeek()
        assertFalse(player.containsVarbit("jadinkos_caught", "common"))
        assertFalse(player["jadinko_reward_claimed", false])
    }

    @Test
    fun `Build an environmental feature`() {
        val player = createPlayer(Tile(2953, 2909))
        player.levels.set(Skill.Construction, 65)
        val patch = GameObjects.find(Tile(2951, 2908), "habitat_feature_patch")
        player.objectOption(patch, "Build")
        tick(2)
        assertEquals("habitat_feature_build", player.interfaces.get("main_screen"))

        player.interfaceOption("habitat_feature_build", "dark_pit", "Confirm")
        assertEquals("none", player["habitat_feature", "none"])
        assertTrue(player.containsMessage("You need a Construction level of 80 to build a dark pit."))

        player.interfaceOption("habitat_feature_build", "pond", "Confirm")
        tick(3)
        assertEquals("pond", player["habitat_feature", "none"])
        assertTrue(player.containsMessage("You build a serene-looking pond."))
        assertEquals("habitat_feature_pond", patch.def(player).stringId)
        assertEquals(0.0, player.experience.get(Skill.Construction))

        player.objectOption(patch, "Build")
        tick(2)
        player.interfaceOption("habitat_feature_build", "pond", "Confirm")
        assertTrue(player.containsMessage("You already have that feature in place. No need to build it again."))
        player.interfaceOption("habitat_feature_build", "none", "Confirm")
        tick(3)
        assertEquals("habitat_feature_empty", patch.def(player).stringId)
        assertTrue(player.containsMessage("You remove the environmental feature, leaving the patch clear."))
    }

    @Test
    fun `Every flower attracts a different god each week`() {
        setRandom(Random(1))
        val combinations = (0 until 100).map {
            val player = createPlayer(Tile(2955, 2908))
            player.updateJadinkoWeek()
            listOf("saradomin", "guthix", "zamorak").map { player["jadinko_${it}_flower", ""] }
        }

        assertTrue(combinations.all { it.toSet() == setOf("red", "green", "blue") })
        assertEquals(6, combinations.toSet().size)
    }

    @Test
    fun `Building opens on the current feature`() {
        mockkStatic("world.gregs.voidps.engine.client.EncodeExtensionsKt")
        try {
            val player = createPlayer(Tile(2953, 2909))
            player["habitat_feature"] = "boneyard"
            player.open("habitat_feature_build")

            verify { player.sendScript("habitat_feature_select", 7, 56) }
        } finally {
            unmockkStatic("world.gregs.voidps.engine.client.EncodeExtensionsKt")
        }
    }
}

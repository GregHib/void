package content.minigame.herblore_habitat

import FakeRandom
import WorldTest
import interfaceOption
import itemOnObject
import itemOption
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import set
import world.gregs.voidps.engine.client.instruction.InterfaceHandler
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HabitatTravelTest : WorldTest() {

    @TestFactory
    fun `Teleport to the habitat`() = listOf("juju_teleport_spiritbag", "witchdoctor_mask").map { item ->
        dynamicTest("Teleport with $item") {
            val player = createPlayer(Tile(3221, 3218))
            player.inventory.add(item)
            player.itemOption("Teleport", item)
            tick(10)

            assertTrue(player.tile in Areas["herblore_habitat_teleport"])
            assertEquals(if (item == "witchdoctor_mask") 1 else 0, player.inventory.count(item))
        }
    }

    @Test
    fun `Teleport with a worn mask`() {
        val player = createPlayer(Tile(3221, 3218))
        player.equipment.set(EquipSlot.Hat.index, "witchdoctor_mask")
        tick()
        player.itemOption("Teleport", "witchdoctor_mask", id = "worn_equipment", component = "hat_slot", optionIndex = 1, inventory = "worn_equipment", slot = EquipSlot.Hat.index)
        tick(10)

        assertTrue(player.tile in Areas["herblore_habitat_teleport"])
    }

    @TestFactory
    fun `Climb between the camps`() = listOf(
        Triple(Tile(2954, 2941), Tile(2955, 2942), Tile(2955, 2940)),
        Triple(Tile(2949, 2916), Tile(2950, 2917), Tile(2950, 2915)),
        Triple(Tile(2952, 2901), Tile(2953, 2902), Tile(2953, 2900)),
    ).map { (fence, north, south) ->
        dynamicTest("Climb vine at $fence") {
            val vine = GameObjects.find(fence, "habitat_climbable_vine")
            val player = createPlayer(north)
            player.objectOption(vine, "Climb")
            tick(6)
            assertEquals(south, player.tile)
            player.objectOption(vine, "Climb")
            tick(6)
            assertEquals(north, player.tile)
        }
    }

    @Test
    fun `Cross to the island and back`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(Tile(2962, 2904))
        player.levels.set(Skill.Agility, 55)
        fun step(tile: Tile, id: String, option: String, end: Tile) {
            player.objectOption(GameObjects.find(tile, id), option)
            tick(12)
            assertEquals(end, player.tile, "$option $id")
        }
        step(Tile(2963, 2904), "habitat_vine_ground_climb_up", "Climb-up", Tile(2964, 2904, 1))
        step(Tile(2966, 2903, 1), "habitat_vine_top_climb_up", "Climb-up", Tile(2966, 2903, 2))
        step(Tile(2968, 2903, 2), "habitat_vine_cross", "Cross", Tile(2972, 2903, 2))
        step(Tile(2973, 2903, 2), "habitat_vine_top_climb_down", "Climb-down", Tile(2974, 2903, 1))
        assertEquals(30.0, player.experience.get(Skill.Agility))
        step(Tile(2977, 2906, 1), "habitat_vine_ground_climb_down", "Climb-down", Tile(2978, 2906))

        step(Tile(2977, 2906), "habitat_vine_ground_climb_up", "Climb-up", Tile(2976, 2906, 1))
        step(Tile(2973, 2903, 1), "habitat_vine_top_climb_up", "Climb-up", Tile(2973, 2903, 2))
        step(Tile(2971, 2903, 2), "habitat_vine_cross", "Cross", Tile(2967, 2903, 2))
        step(Tile(2966, 2903, 2), "habitat_vine_top_climb_down", "Climb-down", Tile(2965, 2903, 1))
        step(Tile(2963, 2904, 1), "habitat_vine_ground_climb_down", "Climb-down", Tile(2962, 2904))
    }

    @Test
    fun `Island needs 55 agility`() {
        val player = createPlayer(Tile(2962, 2904))
        player.levels.set(Skill.Agility, 54)
        player.objectOption(GameObjects.find(Tile(2963, 2904), "habitat_vine_ground_climb_up"), "Climb-up")
        tick(6)
        assertEquals(0, player.tile.level)
    }

    @Test
    fun `Fill vials from the cauldron`() {
        val player = createPlayer(Tile(2952, 2934))
        player.inventory.add("juju_vial", 3)
        player.itemOnObject(GameObjects.find(Tile(2952, 2936), "habitat_cauldron"), 0)
        tick(8)
        assertEquals(3, player.inventory.count("juju_vial_of_water"))
    }

    @Test
    fun `Store potions with the leprechaun`() {
        val player = createPlayer(Tile(2953, 2909))
        player.inventory.add("guthixs_gift_3", 20)
        player.inventory.add("guthixs_gift_2")
        player["habitat_store_guthixs_gift"] = 15
        player.open("habitat_potion_store")

        // The client sends the potion shown on the button
        val potion = ItemDefinitions.get("guthixs_gift_3").id
        val handler = InterfaceHandler(get())
        assertEquals("guthixs_gift", handler.getInterfaceItem(player, 74, 3, potion, -1)?.component)
        assertEquals("guthixs_gift", handler.getInterfaceItem(player, 513, 16, potion, -1)?.component)

        player.interfaceOption("habitat_potion_store_side", "guthixs_gift", "Store-1")
        assertEquals(16, player["habitat_store_guthixs_gift", 0])
        player.interfaceOption("habitat_potion_store_side", "guthixs_gift", "Store-All")
        assertEquals(30, player["habitat_store_guthixs_gift", 0])
        assertEquals(5, player.inventory.count("guthixs_gift_3"))
        assertEquals(1, player.inventory.count("guthixs_gift_2"))

        player.interfaceOption("habitat_potion_store", "guthixs_gift", "Remove-5")
        assertEquals(25, player["habitat_store_guthixs_gift", 0])
        player.interfaceOption("habitat_potion_store", "guthixs_gift", "Remove-All")
        assertEquals(28, player.inventory.count("guthixs_gift_3") + 1)
        assertEquals(8, player["habitat_store_guthixs_gift", 0])
    }
}

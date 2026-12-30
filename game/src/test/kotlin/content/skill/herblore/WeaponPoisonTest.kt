package content.skill.herblore

import WorldTest
import containsMessage
import itemOnItem
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WeaponPoisonTest : WorldTest() {

    @TestFactory
    fun `Poison a dagger`() = listOf(
        Triple("weapon_poison", "bronze_dagger_p", "vial"),
        Triple("weapon_poison+", "bronze_dagger_p+", "vial"),
        Triple("weapon_poison++", "bronze_dagger_p++", "vial"),
    ).map { (poison, poisoned, vial) ->
        dynamicTest("Use $poison on a dagger") {
            val player = createPlayer()
            player.inventory.add(poison)
            player.inventory.add("bronze_dagger")

            player.itemOnItem(poison, "bronze_dagger")
            tick(2)

            assertEquals(1, player.inventory.count(poisoned))
            assertEquals(1, player.inventory.count(vial))
            assertEquals(0, player.inventory.count(poison))
            assertEquals(0, player.inventory.count("bronze_dagger"))
        }
    }

    @Test
    fun `One dose poisons five arrows of a stack`() {
        val player = createPlayer()
        player.inventory.add("bronze_arrow", 20)
        player.inventory.add("weapon_poison")

        player.itemOnItem("bronze_arrow", "weapon_poison")
        tick(2)

        assertEquals(5, player.inventory.count("bronze_arrow_p"))
        assertEquals(15, player.inventory.count("bronze_arrow"))
        assertEquals(1, player.inventory.count("vial"))
    }

    @Test
    fun `Fewer than five arrows can't be poisoned`() {
        val player = createPlayer()
        player.inventory.add("weapon_poison")
        player.inventory.add("bronze_arrow", 3)

        player.itemOnItem("weapon_poison", "bronze_arrow")
        tick(2)

        assertEquals(3, player.inventory.count("bronze_arrow"))
        assertEquals(1, player.inventory.count("weapon_poison"))
        assertTrue(player.containsMessage("You need five bronze arrows to poison them."))
    }

    @Test
    fun `Dungeoneering poison only works on dungeoneering weapons`() {
        val player = createPlayer()
        player.inventory.add("weak_weapon_poison")
        player.inventory.add("novite_dagger")
        player.inventory.add("bronze_dagger")

        player.itemOnItem("weak_weapon_poison", "bronze_dagger")
        tick(2)
        player.itemOnItem("weak_weapon_poison", "novite_dagger")
        tick(2)

        assertEquals(1, player.inventory.count("bronze_dagger"))
        assertEquals(1, player.inventory.count("novite_dagger_p"))
        assertEquals(1, player.inventory.count("vial_dungeoneering"))
    }

    @Test
    fun `Splitting a stack needs a free slot`() {
        val player = createPlayer()
        player.inventory.add("bronze_arrow", 20)
        player.inventory.add("weapon_poison")
        player.inventory.add("shark", 26)

        player.itemOnItem("weapon_poison", "bronze_arrow")
        tick(2)

        assertEquals(20, player.inventory.count("bronze_arrow"))
        assertEquals(1, player.inventory.count("weapon_poison"))
    }

    @Test
    fun `Karambwan paste poisons a spear and is used up`() {
        val player = createPlayer()
        player.inventory.add("karambwan_paste_poison")
        player.inventory.add("bronze_spear")

        player.itemOnItem("karambwan_paste_poison", "bronze_spear")
        tick(2)

        assertEquals(1, player.inventory.count("bronze_spear_kp"))
        assertEquals(1, player.inventory.count)
    }

    @Test
    fun `Karambwan paste does nothing to a dagger`() {
        val player = createPlayer()
        player.inventory.add("karambwan_paste_poison")
        player.inventory.add("bronze_dagger")

        player.itemOnItem("karambwan_paste_poison", "bronze_dagger")
        tick(2)

        assertEquals(1, player.inventory.count("karambwan_paste_poison"))
        assertEquals(1, player.inventory.count("bronze_dagger"))
    }

    @Test
    fun `Cleaning cloth removes poison`() {
        val player = createPlayer()
        player.inventory.add("cleaning_cloth")
        player.inventory.add("bronze_arrow", 5)
        player.inventory.add("bronze_arrow_p++", 10)

        player.itemOnItem("cleaning_cloth", "bronze_arrow_p++")
        tick()

        assertEquals(15, player.inventory.count("bronze_arrow"))
        assertEquals(2, player.inventory.count)
        assertEquals(1, player.inventory.count("cleaning_cloth"))
    }
}

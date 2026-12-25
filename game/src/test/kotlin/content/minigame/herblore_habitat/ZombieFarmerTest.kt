package content.minigame.herblore_habitat

import WorldTest
import content.skill.farming.Farming
import npcOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ZombieFarmerTest : WorldTest() {

    private fun pay(player: Player, option: String) {
        val farmer = createNPC("zombie_farmer_kharazi_jungle", player.tile.addX(1))
        player.npcOption(farmer, option)
        tick(2)
        player.skipDialogues()
        tick(1)
    }

    @TestFactory
    fun `Pay to protect a crop`() = listOf(
        listOf("Pay (tree patch)", "farming_fruit_tree_patch_herblore_habitat", "orange_2", "strawberries_5", 3),
        listOf("Pay (tree patch)", "farming_fruit_tree_patch_herblore_habitat", "banana_1", "apples_5", 4),
        listOf("Pay (tree patch)", "farming_fruit_tree_patch_herblore_habitat", "apple_1", "sweetcorn", 9),
        listOf("Pay (bush patch)", "farming_vine_bush_patch_herblore_habitat", "lergberry_0", "red_vine_blossom", 3),
        listOf("Pay (bush patch)", "farming_vine_bush_patch_herblore_habitat", "kalferberry_3", "lergberries", 3),
        listOf("Pay (herb patch)", "farming_vine_herb_patch_herblore_habitat", "erzille_1", "green_vine_blossom", 3),
        listOf("Pay (herb patch)", "farming_vine_herb_patch_herblore_habitat", "samaden_1", "kalferberries", 5),
    ).map { (option, patch, value, item, amount) ->
        dynamicTest("Protect $value") {
            val player = createPlayer(Tile(2951, 2911))
            player.inventory.add(item as String, amount as Int)
            player[patch as String] = value as String

            pay(player, option as String)

            assertTrue(player["${patch}_protect", false])
            assertEquals(0, player.inventory.count(item))
        }
    }

    @Test
    fun `No payment no help`() {
        val player = createPlayer(Tile(2951, 2911))
        player.inventory.add("lergberries", 2)
        player["farming_vine_bush_patch_herblore_habitat"] = "kalferberry_3"

        pay(player, "Pay (bush patch)")

        assertFalse(player["farming_vine_bush_patch_herblore_habitat_protect", false])
        assertEquals(2, player.inventory.count("lergberries"))
    }

    @Test
    fun `Protected crop never gets diseased`() {
        val player = createPlayer(Tile(2951, 2911))
        player["farming_vine_herb_patch_herblore_habitat_protect"] = true
        val farming = scripts.filterIsInstance<Farming>().first()

        repeat(500) {
            assertFalse(farming.disease(player, "farming_vine_herb_patch_herblore_habitat", "samaden", "2"))
        }
    }

    @Test
    fun `Nothing to protect in an empty patch`() {
        val player = createPlayer(Tile(2951, 2911))
        player.inventory.add("lergberries", 3)
        player["farming_vine_bush_patch_herblore_habitat"] = "weeds_0"

        pay(player, "Pay (bush patch)")

        assertEquals(3, player.inventory.count("lergberries"))
    }
}

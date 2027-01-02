package content.skill.cooking

import WorldTest
import interfaceOption
import itemOnItem
import itemOnObject
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.Rows
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove

internal class CocktailTest : WorldTest() {

    private val garnishes = mapOf(
        "fruit_blast" to listOf("lemon_slices"),
        "pineapple_punch" to listOf("lime_chunks", "pineapple_chunks", "orange_slices"),
        "wizard_blizzard" to listOf("pineapple_chunks", "lime_slices"),
        "short_green_guy" to listOf("lime_slices", "equa_leaves"),
        "blurberry_special" to listOf("lemon_chunks", "orange_chunks", "equa_leaves", "lime_slices"),
    )

    @TestFactory
    fun `Mix, pour and garnish`() = listOf(
        "fruit_blast" to 50.0,
        "pineapple_punch" to 70.0,
        "wizard_blizzard" to 110.0,
        "short_green_guy" to 120.0,
        "blurberry_special" to 180.0,
    ).map { (drink, xp) ->
        dynamicTest("Make a $drink") {
            val player = mix(drink)
            val mixed = Rows.get("gnome_cocktails.$drink").item("mixed")
            assertEquals(30.0, player.experience.get(Skill.Cooking))
            for (garnish in garnishes.getValue(drink)) {
                player.inventory.add(garnish)
            }
            player.itemOption("Pour", mixed)
            tick()
            assertFalse(player.inventory.contains(drink))

            player.inventory.add("cocktail_glass")
            player.itemOption("Pour", mixed)
            tick()
            assertEquals(xp, player.experience.get(Skill.Cooking))
            assertEquals(setOf(drink, "cocktail_shaker"), items(player))
        }
    }

    @Test
    fun `Make a chocolate saturday`() {
        val player = mix("chocolate_saturday")
        assertEquals(setOf("mixed_saturday_shaker", "bucket"), items(player))
        player.inventory.remove("bucket")
        player.inventory.add("cocktail_glass")
        player.itemOption("Pour", "mixed_saturday_shaker")
        assertEquals(setOf("mixed_saturday_poured", "cocktail_shaker"), items(player))

        heat(player, "mixed_saturday_poured")
        assertEquals(setOf("mixed_saturday_heated", "cocktail_shaker"), items(player))

        player.itemOption("Add-ingreds", "mixed_saturday_heated")
        assertTrue(player.inventory.contains("mixed_saturday_heated"))
        player.inventory.add("chocolate_dust")
        player.inventory.add("pot_of_cream")
        player.itemOption("Add-ingreds", "mixed_saturday_heated")
        assertEquals(setOf("chocolate_saturday", "cocktail_shaker"), items(player))
        assertEquals(170.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Make a drunk dragon`() {
        val player = mix("drunk_dragon")
        player.inventory.add("cocktail_glass")
        player.itemOption("Pour", "mixed_dragon_shaker")
        player.inventory.add("pineapple_chunks")
        player.inventory.add("pot_of_cream")
        player.itemOption("Add-ingreds", "mixed_dragon_poured")
        assertEquals(setOf("mixed_dragon_garnished", "cocktail_shaker"), items(player))

        heat(player, "mixed_dragon_garnished")
        assertEquals(setOf("drunk_dragon", "cocktail_shaker"), items(player))
        assertEquals(160.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Pour by using the glass on the shaker`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("mixed_blast")
        player.inventory.add("lemon_slices")
        player.inventory.add("cocktail_glass")
        player.itemOnItem("cocktail_glass", "mixed_blast")
        tick()
        assertEquals(setOf("fruit_blast", "cocktail_shaker"), items(player))
    }

    @Test
    fun `Need every ingredient and the level to mix`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Cooking, 19)
        player.inventory.add("cocktail_shaker")
        player.inventory.add("vodka")
        player.inventory.add("lime", 3)
        player.itemOption("Mix-cocktail", "cocktail_shaker")
        tick()
        make(player, "short_green_guy")
        tick()
        assertTrue(player.inventory.contains("cocktail_shaker"))

        player.levels.set(Skill.Cooking, 20)
        player.inventory.remove("lime")
        make(player, "short_green_guy")
        tick()
        assertTrue(player.inventory.contains("cocktail_shaker"))
        assertEquals(2, player.inventory.count("lime"))
        assertTrue(player.hasOpen("gnome_cocktails"))

        player.inventory.add("lime")
        make(player, "short_green_guy")
        tick()
        assertEquals(setOf("mixed_sgg"), items(player))
        assertFalse(player.hasOpen("gnome_cocktails"))
    }

    private fun mix(drink: String): Player {
        val row = Rows.get("gnome_cocktails.$drink")
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Cooking, row.int("level"))
        player.inventory.add("cocktail_shaker")
        val amounts = row.intList("amounts")
        for ((index, item) in row.itemList("ingredients").withIndex()) {
            player.inventory.add(item, amounts[index])
        }
        player.itemOption("Mix-cocktail", "cocktail_shaker")
        tick()
        make(player, drink)
        tick()
        return player
    }

    // The client sends the item shown on the button
    private fun make(player: Player, drink: String) = player.interfaceOption("gnome_cocktails", drink, "Make", item = Item(drink))

    private fun heat(player: Player, item: String) {
        val range = createObject("cooking_range_lumbridge", emptyTile.addY(1))
        player.itemOnObject(range, player.inventory.indexOf(item))
        tick(8)
    }

    private fun items(player: Player) = player.inventory.items.filter { it.isNotEmpty() }.map { it.id }.toSet()
}

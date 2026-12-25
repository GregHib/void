package content.skill.cooking

import WorldTest
import dialogueOption
import itemOnItem
import itemOnObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class CuttingFruitTest : WorldTest() {

    @TestFactory
    fun `Cut fruit`() = listOf("lemon", "lime", "orange", "pineapple").flatMap { fruit ->
        val slices = if (fruit == "pineapple") "pineapple_ring" else "${fruit}_slices"
        listOf(
            Triple(fruit, "choice1", slices),
            Triple(fruit, "choice2", "${fruit}_chunks"),
        )
    }.map { (fruit, choice, product) ->
        dynamicTest("Cut $fruit into $product") {
            val player = createPlayer(emptyTile)
            player.inventory.add("knife")
            player.inventory.add(fruit)
            player.itemOnItem("knife", fruit)
            tickIf { player.dialogue == null }
            player.dialogueOption(choice, id = "dialogue_skill_creation")
            tick(4)
            assertEquals(if (product == "pineapple_ring") 4 else 1, player.inventory.count(product))
            assertEquals(0, player.inventory.count(fruit))
            assertTrue(player.inventory.contains("knife"))
        }
    }

    @Test
    fun `Carve a calquat keg`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("knife")
        player.inventory.add("calquat_fruit")
        player.itemOnItem("knife", "calquat_fruit")
        tick(4)
        assertTrue(player.inventory.contains("calquat_keg"))
    }

    @Test
    fun `Roast barley into malt`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("barley")
        player.itemOnObject(createObject("cooking_range_lumbridge", emptyTile.addY(1)), 0)
        tick(8)
        assertTrue(player.inventory.contains("barley_malt"))
        assertEquals(0.0, player.experience.get(Skill.Cooking))
    }
}

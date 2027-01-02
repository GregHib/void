package content.skill.cooking.brewing

import WorldTest
import itemOnObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

internal class ApplePressTest : WorldTest() {

    @TestFactory
    fun `Crush apples`() = listOf(
        Triple("farming_applebarrel", Tile(2914, 10192, 1), Tile(2916, 10191, 1)),
        Triple("farming_applebarrel", Tile(3676, 9958), Tile(3676, 9956)),
        Triple("mourning_orchard_applebarrel", Tile(2484, 3374), Tile(2484, 3371)),
    ).map { (id, tile, start) ->
        dynamicTest("Crush apples at $tile") {
            val player = createPlayer(start)
            player.levels.set(Skill.Cooking, 14)
            player.inventory.add("cooking_apple", 5)
            player.inventory.add("bucket", 2)
            val barrel = GameObjects.find(tile, "${id}_empty")

            player.itemOnObject(barrel, 0)
            tickIf { GameObjects.findOrNull(tile, "${id}_mush") == null }
            assertEquals(5, player.inventory.count("cooking_apple"))
            tickIf { !player.inventory.contains("apple_mush") }

            assertEquals(1, player.inventory.count("cooking_apple"))
            assertEquals(1, player.inventory.count("bucket"))
            assertEquals(1, player.inventory.count("apple_mush"))
            assertEquals(tile.add(2, 1), player.tile)
            tick(10)
            assertNotNull(GameObjects.findOrNull(tile, "${id}_empty"))
        }
    }

    @Test
    fun `Need a bucket, four apples and the level`() {
        val player = createPlayer(Tile(3676, 9959))
        val barrel = GameObjects.find(Tile(3676, 9958), "farming_applebarrel_empty")
        for ((level, apples, buckets) in listOf(Triple(13, 4, 1), Triple(14, 3, 1), Triple(14, 4, 0))) {
            player.levels.set(Skill.Cooking, level)
            player.inventory.clear()
            player.inventory.add("cooking_apple", apples)
            if (buckets > 0) {
                player.inventory.add("bucket")
            }
            player.itemOnObject(barrel, 0)
            tick(30)
            assertEquals(apples, player.inventory.count("cooking_apple"))
            assertEquals(0, player.inventory.count("apple_mush"))
        }
    }
}

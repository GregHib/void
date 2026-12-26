package content.minigame.shades_of_mortton

import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skipDialogues
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.item.drop.DropTable
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShadeCatacombsTest : WorldTest() {

    private val metals = listOf("bronze", "steel", "black", "silver")
    private val colours = listOf("red", "brown", "crimson", "black", "purple")

    @ParameterizedTest
    @CsvSource("'', false", "bronze_key_red, true", "silver_key_purple, true", "vial, false")
    fun `Entering needs a key`(key: String, enters: Boolean) {
        val player = createPlayer(Tile(3484, 3322))
        player["shades_of_mortton"] = "completed"
        if (key.isNotEmpty()) {
            player.inventory.add(key)
        }

        player.objectOption(GameObjects.find(Tile(3483, 3320), "shade_catacombs_entrance"), "Open")
        tick(4)

        assertEquals(enters, player.tile == Tile(3493, 9725))
        if (enters) {
            assertTrue(player.inventory.contains(key))
            player.objectOption(GameObjects.find(Tile(3492, 9726), "shade_catacombs_exit"), "Open")
            tick(4)
            assertEquals(Tile(3484, 3321), player.tile)
        }
    }

    @ParameterizedTest
    @CsvSource(
        "3479, 9723, bronze",
        "3486, 9710, steel",
        "3472, 9674, black",
        "3461, 9702, silver",
    )
    fun `Doors open for keys of the same metal or better`(x: Int, y: Int, metal: String) {
        val tile = Tile(x, y)
        for (key in metals) {
            val door = GameObjects.find(tile, "solid_${metal}_door_closed")
            val vertical = door.rotation % 2 == 0
            val player = createPlayer(tile, "$metal$key")
            player.inventory.add("${key}_key_brown")

            player.objectOption(door, "Open")
            tick(4)

            val opens = metals.indexOf(key) >= metals.indexOf(metal)
            assertEquals(opens, if (vertical) player.tile.x != x else player.tile.y != y, "$key on $metal")
            assertTrue(player.inventory.contains("${key}_key_brown"))
            tick(5)
        }
    }

    @Test
    fun `Leaving a room doesn't need a key`() {
        val door = GameObjects.find(Tile(3472, 9674), "solid_black_door_closed")
        val player = createPlayer(Tile(3473, 9674))

        player.objectOption(door, "Open")
        tick(4)

        assertEquals(Tile(3472, 9674), player.tile)
    }

    @Test
    fun `Chests only open with their own key`() {
        val chest = Tile(3475, 9726)
        val player = createPlayer(Tile(3475, 9725))
        player.inventory.add("bronze_key_brown")

        player.itemOnObject(GameObjects.find(chest, "shade_chest_bronze_red_closed"), 0)
        tick(2)
        assertTrue(player.inventory.contains("bronze_key_brown"))
        assertTrue(player.containsMessage("You need a bronze key with a red trim to open this chest."))

        player.inventory.add("bronze_key_red")
        player.objectOption(GameObjects.find(chest, "shade_chest_bronze_red_closed"), "Open")
        tick(1)
        assertEquals("shade_chest_bronze_red_opened", GameObjects.find(chest) { it.id.startsWith("shade_chest") }.id)
        assertTrue(!player.inventory.contains("bronze_key_red"))
        assertTrue(player.inventory.count("coins") <= 200)
        assertTrue(player.inventory.items.count { it.isNotEmpty() } >= 2)
        player.skipDialogues()
        tick(4)
        assertEquals("shade_chest_bronze_red_closed", GameObjects.find(chest) { it.id.startsWith("shade_chest") }.id)
    }

    @Test
    fun `Rewards are dropped with a full inventory`() {
        val player = createPlayer(Tile(3475, 9725))
        player.inventory.add("bronze_key_red")
        player.inventory.add("vial", 27)

        player.itemOnObject(GameObjects.find(Tile(3475, 9726), "shade_chest_bronze_red_closed"), 0)
        tick(1)

        assertTrue(player.inventory.isFull())
        assertFalse(player.inventory.contains("bronze_key_red"))
        assertEquals(27, player.inventory.count("vial"))
        assertTrue(player.inventory.count("coins") == 0 || FloorItems.at(player.tile).isEmpty())
    }

    @Test
    fun `Every reward table is valid`() {
        val drops = get<DropTables>()
        val tables = metals.flatMap { metal -> colours.map { "shade_${metal}_chest_$it" } } +
            listOf("loar", "phrin", "riyl", "asyn", "fiyr").map { "${it}_cremation" } +
            listOf("serum_207_reward", "serum_208_reward")
        for (name in tables) {
            validate(name, drops.getValue(name))
        }
        for (metal in metals) {
            assertTrue(!Tables.intRange("shade_chests.$metal.value").isEmpty())
        }
    }

    private fun validate(name: String, table: DropTable) {
        assertEquals(table.roll, table.drops.sumOf { it.chance }, name)
        for (drop in table.drops) {
            when (drop) {
                is DropTable -> validate(name, drop)
                is ItemDrop -> assertTrue(ItemDefinitions.contains(drop.id), "$name ${drop.id}")
                else -> {}
            }
        }
    }
}

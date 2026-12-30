package world.gregs.voidps.engine.entity.item.drop

import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import world.gregs.voidps.cache.config.data.InventoryDefinition
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.InventoryDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Levels
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.restrict.NoRestrictions
import world.gregs.voidps.engine.inv.stack.ItemDependentStack
import world.gregs.voidps.type.Tile
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DropTablesTest {

    private val tables = DropTables()

    @Test
    fun `Load from toml`() {
        val uri = DropTablesTest::class.java.getResource("drop-table.toml")!!.toURI()
        ItemDefinitions.clear()
        val decoder = DropTables().load(listOf(uri.path))
        val table = decoder.getValue("test_drop_table")
        assertNotNull(table)
        assertNull(decoder.get("invalid_drop_table"))

        assertEquals(TableType.All, table.type)
        assertEquals(1, table.chance)
        val drops = table.drops
        val bones = drops.first() as ItemDrop
        assertEquals("bones", bones.id)
        assertEquals(1..1, bones.amount)

        val subTable = drops.last() as DropTable
        assertEquals(TableType.First, subTable.type)
        assertEquals(1, subTable.chance)
        val subDrops = subTable.drops
        var drop = subDrops[0] as ItemDrop
        assertEquals("coins", drop.id)
        assertEquals(10..10, drop.amount)
        assertEquals(2, drop.chance)
        assertNull(drop.predicate)

        drop = subDrops[1] as ItemDrop
        assertEquals("coins", drop.id)
        assertEquals(1..1, drop.amount)
        assertEquals(1, drop.chance)
        assertNull(drop.predicate)

        drop = subDrops[2] as ItemDrop
        assertEquals("air_rune", drop.id)
        assertEquals(1..1, drop.amount)
        assertEquals(1, drop.chance)
        assertNotNull(drop.predicate)
        Settings.load(mapOf("world.members" to "true"))
        assertFalse(drop.predicate!!.invoke(Player()))
        Settings.load(mapOf("world.members" to "false"))
        assertTrue(drop.predicate.invoke(Player()))

        drop = subDrops[3] as ItemDrop
        assertEquals("dragon_dagger", drop.id)
        assertEquals(1..1, drop.amount)
        assertEquals(1, drop.chance)
        assertNotNull(drop.predicate)
        assertFalse(drop.predicate!!.invoke(Player()))
        Settings.load(mapOf("world.members" to "true"))
        assertTrue(drop.predicate.invoke(Player()))

        drop = subDrops[4] as ItemDrop
        assertEquals("coins", drop.id)
        assertEquals(1..5, drop.amount)
        assertEquals(1, drop.chance)
        assertNull(drop.predicate)
    }

    @TestFactory
    fun `Item drop variable equals`() = listOf(true, false, "string", 1234, 1.23, 1234L).map { equals ->
        dynamicTest("Load item drop from map $equals") {
            val drop = ItemDrop(
                id = "item",
                amount = 10..20,
                predicate = tables.dropPredicate(
                    variable = "test",
                    eq = equals,
                ),
            )

            Assertions.assertEquals("item", drop.id)
            Assertions.assertEquals(10..20, drop.amount)
            val variables = Player()
            Assertions.assertFalse(drop.predicate!!.invoke(variables))
            variables["test"] = equals
            Assertions.assertTrue(drop.predicate.invoke(variables))
        }
    }

    @TestFactory
    fun `Item drop variable equals default`() = listOf(true, false, "string", 1234, 1.23, 1234L).map { equals ->
        dynamicTest("Load item drop from map $equals") {
            val drop = ItemDrop(
                id = "item",
                amount = 10..20,
                predicate = tables.dropPredicate(
                    variable = "test",
                    eq = equals,
                    default = equals,
                ),
            )

            Assertions.assertEquals("item", drop.id)
            Assertions.assertEquals(10..20, drop.amount)
            val variables = Player()
            Assertions.assertTrue(drop.predicate!!.invoke(variables))
        }
    }

    @Test
    fun `Item drop with owned item`() {
        val player = Player()
        InventoryDefinitions.set(arrayOf(InventoryDefinition(length = 10)), mapOf("inventory" to 0))
        ItemDefinitions.set(emptyArray(), mapOf("test" to 0))
        player.inventories.normalStack = ItemDependentStack
        player.inventories.validItemRule = NoRestrictions
        player.inventories.player = player
        val drop = ItemDrop(
            id = "item",
            amount = 10..10,

            predicate = tables.dropPredicate(
                owns = "test",
            ),
        )
        Assertions.assertFalse(drop.predicate!!.invoke(player))
        Assertions.assertTrue(player.inventory.add("test"))
        Assertions.assertTrue(drop.predicate.invoke(player))
    }

    @Test
    fun `Item drop lacks item`() {
        val player = Player()
        InventoryDefinitions.set(arrayOf(InventoryDefinition(length = 10)), mapOf("inventory" to 0))
        ItemDefinitions.set(emptyArray(), mapOf("test" to 0))
        player.inventories.normalStack = ItemDependentStack
        player.inventories.validItemRule = NoRestrictions
        player.inventories.player = player
        val drop = ItemDrop(
            id = "item",
            amount = 10..10,
            predicate = tables.dropPredicate(
                lacks = "test",
            ),
        )
        Assertions.assertTrue(drop.predicate!!.invoke(player))
        Assertions.assertTrue(player.inventory.add("test"))
        Assertions.assertFalse(drop.predicate.invoke(player))
    }

    @Test
    fun `Item drop owns and lacks items`() {
        val player = Player()
        InventoryDefinitions.set(arrayOf(InventoryDefinition(length = 10)), mapOf("inventory" to 0))
        ItemDefinitions.set(emptyArray(), mapOf("test" to 0, "unknown" to 1))
        player.inventories.normalStack = ItemDependentStack
        player.inventories.validItemRule = NoRestrictions
        player.inventories.player = player
        val drop = ItemDrop(
            id = "item",
            amount = 10..10,
            predicate = tables.dropPredicate(
                owns = "test",
                lacks = "unknown",
            ),
        )
        Assertions.assertFalse(drop.predicate!!.invoke(player))
        Assertions.assertTrue(player.inventory.add("test"))
        Assertions.assertTrue(drop.predicate.invoke(player))
        Assertions.assertTrue(player.inventory.add("unknown"))
        Assertions.assertFalse(drop.predicate.invoke(player))
    }

    @Test
    fun `Item drop variable within range`() {
        val drop = ItemDrop(
            id = "item",
            amount = 10..20,
            predicate = tables.dropPredicate(
                variable = "test",
                withinMin = 1,
                withinMax = 10,
                default = 5,
            ),
        )
        val variables = Player()
        Assertions.assertTrue(drop.predicate!!.invoke(variables))
        variables["test"] = 11
        Assertions.assertFalse(drop.predicate.invoke(variables))
        variables["test"] = 10
        Assertions.assertTrue(drop.predicate.invoke(variables))
    }

    @Test
    fun `Item drop variable within range and members`() {
        val drop = ItemDrop(
            id = "item",
            amount = 10..20,
            predicate = tables.dropPredicate(
                members = true,
                variable = "test",
                withinMin = 1,
                withinMax = 10,
                default = 5,
            ),
        )
        val variables = Player()
        Settings.load(mapOf("world.members" to "true"))
        Assertions.assertTrue(drop.predicate!!.invoke(variables))
        variables["test"] = 11
        Assertions.assertFalse(drop.predicate.invoke(variables))
        variables["test"] = 10
        Assertions.assertTrue(drop.predicate.invoke(variables))
    }

    @Test
    fun `Item drop skill equals without default`() {
        val drop = ItemDrop(
            id = "item",
            predicate = tables.dropPredicate(
                skill = "summoning",
                eq = 99,
            ),
        )
        val player = Player()
        var level = 98
        player.levels.link(
            player,
            object : Levels.Level {
                override fun getMaxLevel(skill: Skill) = level
            },
        )
        Assertions.assertFalse(drop.predicate!!.invoke(player))
        level = 99
        Assertions.assertTrue(drop.predicate.invoke(player))
    }

    @Test
    fun `Item drop underground`() {
        val underground = tables.dropPredicate(underground = true)!!
        val overground = tables.dropPredicate(underground = false)!!
        val surface = Player(tile = Tile(3222, 3218))
        val dungeon = Player(tile = Tile(3097, 9867))
        Assertions.assertFalse(underground(surface))
        Assertions.assertTrue(underground(dungeon))
        Assertions.assertTrue(overground(surface))
        Assertions.assertFalse(overground(dungeon))
    }

    @Test
    fun `Item drop with more than three conditions checks all of them`() {
        val predicate = tables.dropPredicate(
            members = true,
            underground = true,
            variable = "test",
            default = 0,
            skill = "summoning",
            withinMin = 1,
            withinMax = 10,
        )!!
        val player = Player(tile = Tile(3097, 9867))
        player.levels.link(
            player,
            object : Levels.Level {
                override fun getMaxLevel(skill: Skill) = 99
            },
        )
        Settings.load(mapOf("world.members" to "true"))
        Assertions.assertFalse(predicate(player))
        player["test"] = 5
        Assertions.assertTrue(predicate(player))
        player.tile = Tile(3222, 3218)
        Assertions.assertFalse(predicate(player))
    }

    @Test
    fun `Drops past the roll are unreachable per world type`() {
        val table = DropTable(
            roll = 4,
            drops = listOf(
                ItemDrop("coins", chance = 2),
                ItemDrop("rune", chance = 2, predicate = tables.dropPredicate(members = true)),
                ItemDrop("arrow", chance = 2, predicate = tables.dropPredicate(members = false)),
                ItemDrop("bone"),
            ),
        )
        val gates = listOf(DropTables.Gate("coins"), DropTables.Gate("rune", members = true), DropTables.Gate("arrow", members = false), DropTables.Gate("bone"))
        assertEquals(listOf("bone"), tables.unreachable(table, gates, world = true))
        assertEquals(listOf("bone"), tables.unreachable(table, gates, world = false))
        val fits = table.copy(drops = table.drops.dropLast(1))
        assertEquals(emptyList(), tables.unreachable(fits, gates.dropLast(1), world = true))
    }

    @Test
    fun `Conditional drops count towards the roll`() {
        val table = DropTable(
            roll = 2,
            drops = listOf(ItemDrop("clue", chance = 2), ItemDrop("bone")),
        )
        val gates = listOf(DropTables.Gate("clue", key = "lacks:clue", condition = "a"), DropTables.Gate("bone", key = "quest", condition = "started"))
        assertEquals(listOf("bone"), tables.unreachable(table, gates, world = true))
    }

    @Test
    fun `Drops gated on opposite conditions of the same variable are alternatives`() {
        val table = DropTable(
            roll = 11,
            drops = listOf(ItemDrop("coins", chance = 8), ItemDrop("coins", chance = 3), ItemDrop("animal_skull", chance = 3)),
        )
        val gates = listOf(
            DropTables.Gate("coins"),
            DropTables.Gate("coins", key = "the_dig_site", condition = "false:completed"),
            DropTables.Gate("animal_skull", key = "the_dig_site", condition = "true:completed"),
        )
        assertEquals(emptyList(), tables.unreachable(table, gates, world = true))
    }

    @Test
    fun `Item drop from map`() {
        val drop = ItemDrop(
            id = "item",
            amount = 1..5,
            chance = 5,
            predicate = tables.dropPredicate(
                members = true,
            ),
        )
        Assertions.assertEquals("item", drop.id)
        Assertions.assertEquals(1..5, drop.amount)
        Assertions.assertEquals(5, drop.chance)
    }

    @Test
    fun `Amounts with a minimum above the maximum fail to load`(@TempDir directory: File) {
        ItemDefinitions.clear()
        val file = directory.resolve("inverted.drops.toml")
        file.writeText("[inverted_drop_table]\ndrops = [\n    { id = \"coins\", min = 100, max = 2 },\n]\n")

        assertThrows<IllegalArgumentException> {
            DropTables().load(listOf(file.path))
        }
    }
}

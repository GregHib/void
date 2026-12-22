package content.activity.treasure_trails

import WorldTest
import content.entity.player.inv.item.addOrDrop
import floorItemOption
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.entity.item.drop.DropTable
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile

class ClueCasketsTest : WorldTest() {

    private val tiers = listOf("easy", "medium", "hard", "elite")

    @Test
    fun `Every casket gives a treasure trail item`() {
        val drops = get<DropTables>()
        val player = createPlayer(Tile(3221, 3218))
        for (tier in tiers) {
            val ordinary = drops.getValue("${tier}_casket_common").drops.filterIsInstance<ItemDrop>().map { it.id } + listOf("super_attack_4_noted", "super_strength_4_noted", "super_defence_4_noted")
            repeat(200) {
                player.inventory.clear()
                player.inventory.add("casket_$tier")
                player.itemOption("Open", "casket_$tier")
                assertTrue(player.inventory.items.any { it.isNotEmpty() && it.id !in ordinary }, "$tier casket $it")
            }
        }
    }

    @Test
    fun `Reward tables don't have gaps`() {
        val drops = get<DropTables>()
        for (table in tiers.flatMap { listOf("${it}_casket", "${it}_casket_unique", "${it}_casket_common", "${it}_casket_shared") } + "casket_shared") {
            val definition: DropTable = drops.getValue(table)
            assertEquals(definition.roll, definition.drops.sumOf { it.chance }, table)
        }
    }

    @Test
    fun `Rare rewards have their known rates`() {
        val rates = mapOf(
            "easy" to mapOf("black_platebody_t" to 1168.0, "red_elegant_shirt" to 2336.0, "amulet_of_magic_t" to 292.0),
            "medium" to mapOf("ranger_boots" to 994.0, "pith_helmet" to 497.0, "purple_elegant_skirt" to 1988.0, "cat_mask" to 4970.0, "strength_amulet_t" to 284.0),
            "hard" to mapOf("robin_hood_hat" to 1536.0, "fox_mask" to 4608.0, "red_dragon_mask" to 4608.0, "rune_platebody_gilded" to 16_896.0, "third_age_platebody" to 202_752.0),
            "elite" to mapOf("fury_ornament_kit" to 728.0, "frost_dragon_mask" to 4368.0, "saradomin_bow" to 2227.68, "third_age_druidic_staff" to 185_640.0),
        )
        for ((tier, items) in rates) {
            val table = get<DropTables>().getValue("${tier}_casket")
            for ((item, rate) in items) {
                assertEquals(rate, 1 / chance(table, item), 0.01, "$tier $item")
            }
        }
    }

    private fun chance(table: DropTable, item: String): Double = table.drops.sumOf { drop ->
        val odds = when (drop) {
            is DropTable -> chance(drop, item)
            is ItemDrop -> if (drop.id == item) 1.0 else 0.0
            else -> 0.0
        }
        odds * drop.chance / table.roll
    }

    @Test
    fun `Opening gives rewards`() {
        for ((index, tier) in tiers.withIndex()) {
            val player = createPlayer(Tile(3221, 3218), "player_$index")
            player.inventory.add("casket_$tier")
            player.itemOption("Open", "casket_$tier")
            tick()
            assertTrue(!player.inventory.contains("casket_$tier"))
            assertTrue(player.inventory.items.count { it.isNotEmpty() } >= 1)
            assertTrue(player.hasOpen("clue_reward"))
        }
    }

    @Test
    fun `Rewards which don't fit are dropped`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("shark", 27)
        player.inventory.add("casket_hard")
        player.itemOption("Open", "casket_hard")
        tick()
        assertTrue(player.inventory.isFull())
        assertTrue(FloorItems.at(player.tile).isNotEmpty())
    }

    @Test
    fun `Pouches which don't all fit stay on the floor`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("shark", 26)
        player.addOrDrop("meerkats_pouch", 3)
        val pouches = FloorItems.at(player.tile).single { it.id == "meerkats_pouch" }
        player.floorItemOption(pouches, "Take")
        tick(3)
        assertEquals(0, player.inventory.count("meerkats_pouch"))
        assertTrue(pouches in FloorItems.at(player.tile))

        player.inventory.remove("shark")
        player.floorItemOption(pouches, "Take")
        tick(3)
        assertEquals(3, player.inventory.count("meerkats_pouch"))
        assertTrue(pouches !in FloorItems.at(player.tile))
    }

    @Test
    fun `Caskets always open for players with a court summons`() {
        val player = createPlayer(Tile(3221, 3218))
        for (tier in tiers) {
            repeat(500) {
                player.inventory.clear()
                player.inventory.add("court_summons")
                player.inventory.add("casket_$tier")
                player.itemOption("Open", "casket_$tier")
                assertTrue(player.inventory.items.count { it.isNotEmpty() } >= 2, "$tier casket $it")
                assertEquals(1, player.inventory.count("court_summons"))
            }
        }
    }

    @Test
    fun `Elite combat potions are given together`() {
        val potions = get<DropTables>().getValue("elite_casket_potions").roll().map { it.toItem() }
        assertEquals(listOf("super_attack_4_noted", "super_strength_4_noted", "super_defence_4_noted"), potions.map { it.id })
        assertTrue(potions.all { it.amount == 3 })
    }

    @Test
    fun `Shared rewards grow with the difficulty`() {
        val arrows = tiers.map { tier -> get<DropTables>().getValue("${tier}_casket_shared").drops.filterIsInstance<ItemDrop>().first { it.id == "guthix_arrows" }.amount }
        assertEquals(listOf(20..40, 30..60, 40..80, 50..100), arrows)
    }
}

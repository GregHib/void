package content.activity.treasure_trails

import WorldTest
import content.entity.combat.damageDealers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.drop.DropTable
import world.gregs.voidps.engine.entity.item.drop.DropTables
import world.gregs.voidps.engine.entity.item.drop.ItemDrop
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class ClueDropsTest : WorldTest() {

    private val tile = Tile(3221, 3218)

    @Test
    fun `Monsters drop clues unless already on a trail`() {
        setRandom(Random(0))
        val player = createPlayer(tile)
        assertTrue(kills(player).any { it.startsWith("clue_scroll_easy") })
        for (item in listOf("clue_scroll_medium_4", "scroll_box_hard", "puzzle_casket_elite")) {
            player.inventory.add(item)
            assertEquals(0, kills(player).count { it.startsWith("clue_scroll_") }, item)
            player.inventory.transaction { set(player.inventory.indexOf(item), null) }
        }
    }

    @Test
    fun `Clue rates are sensible for every monster`() {
        val drops = get<DropTables>()
        val monsters = NPCDefinitions.definitions.map { it["drop_table", it.stringId] }.toSet()
        val droppers = monsters.associateWith { drops.get("${it}_drop_table") }.filterValues { it != null }
        val issues = mutableListOf<String>()
        for ((monster, table) in droppers) {
            val rates = listOf("easy", "medium", "hard", "elite").associateWith { chance(table!!, "clue_scroll_$it") }
            rates.filterValues { it > 1 / 15.9 }.forEach { (tier, rate) -> issues.add("$monster drops $tier clues 1/${1 / rate}") }
            if (rates.getValue("elite") * 2 > rates.getValue("hard") + 0.000001) {
                issues.add("$monster has elite clues at more than half the rate of hard clues")
            }
        }
        assertEquals(emptyList<String>(), issues)
        assertTrue(droppers.values.count { chance(it!!, "clue_scroll_elite") > 0.0 } > 15)
    }

    private fun chance(table: DropTable, item: String): Double = table.drops.sumOf { drop ->
        val odds = when (drop) {
            is DropTable -> chance(drop, item)
            is ItemDrop -> if (drop.id.startsWith(item)) 1.0 else 0.0
            else -> 0.0
        }
        odds * (drop.chance.toDouble() / table.roll).let { if (it < 0) 1.0 else it.coerceAtMost(1.0) }
    }

    private fun kills(player: Player): List<String> {
        FloorItems.clear()
        repeat(400) {
            val npc = createNPC("goblin_mohawk_blue", tile.addY(1))
            npc.damageDealers[player] = 50
            npc.levels.set(Skill.Constitution, 0)
        }
        tick(8)
        return FloorItems.at(tile.addY(1)).map { it.id }
    }
}

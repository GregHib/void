package content.activity.treasure_trails

import WorldTest
import content.entity.combat.damageDealers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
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

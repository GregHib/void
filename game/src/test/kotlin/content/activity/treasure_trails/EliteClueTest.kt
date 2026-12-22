package content.activity.treasure_trails

import WorldTest
import containsMessage
import interfaceOption
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class EliteClueTest : WorldTest() {

    @Test
    fun `Spots can be stood on`() {
        val steps = get<StepValidator>()
        val blocked = mutableListOf<String>()
        for (row in Tables.get("elite_clues").rows()) {
            val unreachable = row.tileListOrNull("unreachable") ?: emptyList()
            for (packed in EnumDefinitions.get(row.string("spots")).map!!.values) {
                val id = packed as Int
                val tile = Tile(id shr 14 and 0x3fff, id and 0x3fff, id shr 28)
                if (tile !in unreachable && !steps.canFit(tile, CollisionStrategies.Normal, 1, 0)) {
                    blocked.add("${row.rowId} $tile")
                }
            }
        }
        assertEquals(emptyList<String>(), blocked)
    }

    @Test
    fun `Spot is kept until dug up`() {
        val trail = get<TreasureTrail>()
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("clue_scroll_elite")
        val spot = trail.spot(player, "clue_scroll_elite")
        repeat(10) {
            assertEquals(spot, trail.spot(player, "clue_scroll_elite"))
        }
        player.itemOption("Scan", "clue_scroll_elite")
        assertTrue(player.containsMessage("nothing is in range"))
    }

    @Test
    fun `Digging the spot can bring out a wizard`() {
        val trail = get<TreasureTrail>()
        var wizards = 0
        for (seed in 0 until 10) {
            setRandom(Random(seed))
            val player = createPlayer(Tile(3221, 3218), "player_$seed")
            player.inventory.add("clue_scroll_elite")
            player.inventory.add("spade")
            player["elite_clue_steps_left"] = 1
            player.itemOption("Dig", "spade")
            tick(4)
            assertTrue(player.inventory.contains("clue_scroll_elite"))
            player.tele(trail.spot(player, "clue_scroll_elite"))
            tick()
            player.itemOption("Dig", "spade")
            tick(4)
            if (NPCs.any { it.owner == player && it.id == "guthix_wizard_level_125" }) {
                wizards++
                assertTrue(player.inventory.contains("clue_scroll_elite"))
            } else {
                assertTrue(player.inventory.items.any { it.id.endsWith("casket_elite") })
            }
        }
        assertTrue(wizards in 1..9)
    }

    @Test
    fun `Compass opens`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("clue_scroll_elite_22")
        player.itemOption("Read", "clue_scroll_elite_22")
        tick(2)
        assertTrue(player.hasOpen("clue_compass"))
        val spot = get<TreasureTrail>().spot(player, "clue_scroll_elite_22")
        val packed: Int = player["clue_compass_spot", 0]
        assertEquals(spot, Tile(packed shr 14 and 0x3fff, packed and 0x3fff, packed shr 28))
        player.interfaceOption("clue_compass", "close", "Close")
        assertFalse(player.hasOpen("clue_compass"))
    }

    @Test
    fun `Every knot can be turned back into place`() {
        val player = createPlayer(Tile(3221, 3218))
        for (seed in 0 until 20) {
            setRandom(Random(seed))
            player.inventory.add("puzzle_casket_elite")
            player["elite_clue_seal"] = "celtic_knot"
            player.itemOption("Open", "puzzle_casket_elite")
            tick()
            val knot: String = player["celtic_knot"]!!
            player.interfaceOption(knot, "unlock", "Unlock")
            assertTrue(player.inventory.contains("puzzle_casket_elite"))
            for (arrow in 1..6) {
                val turn = Tables.intList("celtic_knots.$knot.arrows")[arrow - 1]
                if (turn < 0) {
                    repeat(player["celtic_knot_path_${-turn}", 0]) {
                        player.interfaceOption(knot, "rotate_$arrow", optionIndex = 0)
                    }
                }
            }
            player.interfaceOption(knot, "unlock", "Unlock")
            assertTrue(player.inventory.contains("casket_elite"))
            assertFalse(player.hasOpen(knot))
            player.inventory.remove("casket_elite")
        }
    }

    @Test
    fun `Sliding puzzle unseals a scroll box`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("puzzle_scroll_box_elite")
        player["elite_clue_seal"] = "puzzle_box"
        player["puzzle_box_tiles"] = List(25) {
            if (it == 24) {
                23
            } else if (it == 23) {
                24
            } else {
                it
            }
        }
        player.itemOption("Open", "puzzle_scroll_box_elite")
        tick()
        player.interfaceOption("clue_puzzle_box", "tiles", "Move", slot = 24)
        assertTrue(player.inventory.contains("scroll_box_elite"))
        assertFalse(player.contains("puzzle_box_tiles"))
    }
}

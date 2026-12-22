package content.activity.treasure_trails

import WorldTest
import containsMessage
import interfaceOption
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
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
            for (packed in EnumDefinitions.get(row.string("spots")).map!!.values) {
                val id = packed as Int
                val tile = Tile(id shr 14 and 0x3fff, id and 0x3fff, id shr 28)
                if (!steps.canFit(tile, CollisionStrategies.Normal, 1, 0)) {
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
        assertTrue(player.containsMessage("You are too far away"))
        assertTrue(player.containsMessage("Reminder: The scan range of this orb is 22 paces."))

        player.tele(spot.addX(1))
        tick()
        player.itemOption("Scan", "clue_scroll_elite")
        assertTrue(player.containsMessage("The coordinate is 1 pace away."))
    }

    @Test
    fun `Every spot has exactly one obstacle`() {
        val trail = get<TreasureTrail>()
        val obstacles = mutableListOf<String>()
        for (seed in 0 until 20) {
            setRandom(Random(seed))
            val player = createPlayer(Tile(3221, 3218), "player_$seed")
            player.inventory.add("clue_scroll_elite")
            player.inventory.add("spade")
            player["elite_clue_steps_left"] = 1
            player["clue_trail_scroll"] = "clue_scroll_elite"
            player.levels.set(Skill.Constitution, 990)
            player.itemOption("Dig", "spade")
            tick(4)
            assertTrue(player.inventory.contains("clue_scroll_elite"))
            player.tele(trail.spot(player, "clue_scroll_elite"))
            tick()
            player.itemOption("Dig", "spade")
            tick(4)
            if (NPCs.any { it.owner == player && it.id == "guthix_wizard_level_125" }) {
                obstacles.add("wizard")
                assertTrue(player.inventory.contains("clue_scroll_elite"))
                NPCs.single { it.owner == player }.levels.set(Skill.Constitution, 0)
                tick(8)
                player.itemOption("Dig", "spade")
                tick(4)
                assertTrue(player.inventory.contains("casket_elite"))
            } else {
                obstacles.add(player["elite_clue_obstacle", ""])
                assertTrue(player.inventory.contains("puzzle_casket_elite"))
            }
        }
        assertEquals(setOf("wizard", "puzzle_box", "celtic_knot"), obstacles.toSet())
    }

    @Test
    fun `Picture stays the same until the puzzle is solved`() {
        setRandom(Random(0))
        val player = createPlayer(Tile(3221, 3218))
        val pictures = mutableSetOf<Int>()
        repeat(40) {
            player.inventory.add("puzzle_casket_elite")
            player["elite_clue_obstacle"] = "puzzle_box"
            player.itemOption("Open", "puzzle_casket_elite")
            val picture: Int = player["puzzle_box_picture"]!!
            player.itemOption("Open", "puzzle_casket_elite")
            assertEquals(picture, player["puzzle_box_picture"])
            pictures.add(picture)
            player.inventory.remove("puzzle_casket_elite")
            player.clear("puzzle_box_tiles")
        }
        assertEquals(setOf(18841, 18865, 18889, 18913), pictures)
    }

    @Test
    fun `Puzzles are reset by logging out`() {
        for (variable in listOf("puzzle_box_tiles", "puzzle_box_solved")) {
            assertFalse(VariableDefinitions.get(variable)!!.persistent, variable)
        }
        assertTrue(VariableDefinitions.get("elite_clue_obstacle")!!.persistent)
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
            player["elite_clue_obstacle"] = "celtic_knot"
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
        player["elite_clue_obstacle"] = "puzzle_box"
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

    @Test
    fun `Losing a clue removes its arrow`() {
        val trail = get<TreasureTrail>()
        val player = createPlayer(Tile(3221, 3218))
        for (dropped in listOf(true, false)) {
            player.inventory.add("clue_scroll_elite")
            player.tele(trail.spot(player, "clue_scroll_elite"))
            player.itemOption("Scan", "clue_scroll_elite")
            assertTrue(player.viewport!!.hints.any { it != 0 })
            if (dropped) {
                player.itemOption("Drop", "clue_scroll_elite")
            } else {
                player.levels.set(Skill.Constitution, 0)
            }
            tick()
            assertTrue(player.viewport!!.hints.all { it == 0 })
        }
    }

    @Test
    fun `Dropping a clue doesn't send the next one to its spot`() {
        val trail = get<TreasureTrail>()
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("clue_scroll_elite")
        val spot = trail.spot(player, "clue_scroll_elite")
        player.itemOption("Drop", "clue_scroll_elite")
        tick()
        assertFalse(player.inventory.contains("clue_scroll_elite"))
        assertEquals(spot, trail.spot(player, "clue_scroll_elite"))

        player.inventory.add("clue_scroll_elite_5")
        val packed = trail.spot(player, "clue_scroll_elite_5").let { it.level shl 28 or (it.x shl 14) or it.y }
        assertTrue(EnumDefinitions.get(Tables.string("elite_clues.clue_scroll_elite_5.spots")).map!!.containsValue(packed))
    }

    @Test
    fun `Solving an old puzzle box doesn't affect the elite one`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("puzzle_box")
        player.inventory.add("puzzle_casket_elite")
        player["elite_clue_obstacle"] = "puzzle_box"
        val solved = List(25) { it }
        val nearly = solved.take(23) + listOf(24, 23)
        player["puzzle_box_tiles"] = nearly
        player.itemOption("Open", "puzzle_box")
        player.interfaceOption("clue_puzzle_box", "tiles", "Move", slot = 24)
        assertTrue(player["puzzle_box_solved", false])

        player.itemOption("Open", "puzzle_casket_elite")
        assertNotEquals(solved, player.get<List<Int>>("puzzle_box_tiles"))
        player["puzzle_box_tiles"] = nearly
        player.interfaceOption("clue_puzzle_box", "tiles", "Move", slot = 24)
        assertTrue(player.inventory.contains("casket_elite"))
    }
}

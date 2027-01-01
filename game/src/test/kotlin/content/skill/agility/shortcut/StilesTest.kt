package content.skill.agility.shortcut

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Delta
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class StilesTest : WorldTest() {

    @TestFactory
    fun `Climb east facing stile`() = listOf(
        Delta(0, 0) to Tile(2648, 3375),
        Delta(-1, 0) to Tile(2648, 3375),
        Delta(0, -1) to Tile(2648, 3375),
        Delta(0, 1) to Tile(2648, 3375),
        Delta(1, 0) to Tile(2647, 3375),
        Delta(2, 0) to Tile(2647, 3375),
        Delta(1, -1) to Tile(2647, 3375),
        Delta(1, 1) to Tile(2647, 3375),
    ).map { (delta, target) ->
        dynamicTest("Climb east stile from $delta to $target") {
            val objTile = Tile(2647, 3375)
            val obj = GameObjects.find(objTile, "ardougne_farm_stile")
            val player = createPlayer(objTile.add(delta))

            player.objectOption(obj, "Climb-over")

            tick(4)

            assertEquals(target, player.tile)
        }
    }

    @TestFactory
    fun `Climb north facing stile`() = listOf(
        Delta(0, 0) to Tile(3197, 3277),
        Delta(0, -1) to Tile(3197, 3277),
        Delta(-1, 0) to Tile(3197, 3277),
        Delta(1, 0) to Tile(3197, 3277),
        Delta(0, 1) to Tile(3197, 3276),
        Delta(0, 2) to Tile(3197, 3276),
        Delta(-1, 1) to Tile(3197, 3276),
        Delta(1, 1) to Tile(3197, 3276),
    ).map { (delta, target) ->
        dynamicTest("Climb north stile from $delta to $target") {
            val objTile = Tile(3197, 3276)
            val obj = GameObjects.find(objTile, "freds_farm_stile")
            val player = createPlayer(objTile.add(delta))

            player.objectOption(obj, "Climb-over")

            tick(4)

            assertEquals(target, player.tile)
        }
    }

    @TestFactory
    fun `Climb the Meiyerditch broken fence`() = listOf(
        Delta(0, 0) to Tile(3584, 3264),
        Delta(0, -1) to Tile(3584, 3264),
        Delta(-1, 0) to Tile(3584, 3264),
        Delta(0, 1) to Tile(3584, 3263),
        Delta(0, 2) to Tile(3584, 3263),
        Delta(-1, 1) to Tile(3584, 3263),
    ).map { (delta, target) ->
        dynamicTest("Climb broken fence from $delta to $target") {
            val objTile = Tile(3584, 3263)
            val obj = GameObjects.find(objTile, "meiyerditch_broken_fence")
            val player = createPlayer(objTile.add(delta))

            player.objectOption(obj, "Climb-over")

            tick(4)

            assertEquals(target, player.tile)
        }
    }

    @TestFactory
    fun `Squeeze through railings`() = listOf(
        Triple("draynor_manor_broken_railing", Tile(3083, 3353), 28),
        Triple("combat_training_camp_railing", Tile(2522, 3375), 1),
    ).flatMap { (id, tile, level) ->
        listOf(tile to tile.addX(1), tile.addX(1) to tile).map { (start, end) ->
            dynamicTest("Squeeze through $id from $start") {
                val player = createPlayer(start)
                player.levels.set(Skill.Agility, level)

                player.objectOption(GameObjects.find(tile, id), "Squeeze-through")
                tick(6)

                assertEquals(end, player.tile)
            }
        }
    }

    @Test
    fun `Can't squeeze through draynor manor railing without level`() {
        val player = createPlayer(Tile(3083, 3353))
        player.levels.set(Skill.Agility, 27)

        player.objectOption(GameObjects.find(Tile(3083, 3353), "draynor_manor_broken_railing"), "Squeeze-through")
        tick(6)

        assertTrue(player.containsMessage("You need an Agility level of 28"))
        assertEquals(Tile(3083, 3353), player.tile)
    }
}

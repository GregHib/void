package content.skill.agility.shortcut

import FakeRandom
import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class LogBalanceTest : WorldTest() {

    @Test
    fun `Walk west across coal truck log`() {
        val player = createPlayer(Tile(2602, 3478))
        player.levels.set(Skill.Agility, 20)
        val log = GameObjects.find(Tile(2602, 3477), "coal_truck_log_balance")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2598, 3477), player.tile)
        assertEquals(8.5, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walk east across coal truck log`() {
        val player = createPlayer(Tile(2598, 3477))
        player.levels.set(Skill.Agility, 20)
        val log = GameObjects.find(Tile(2599, 3477), "coal_truck_log_balance")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2603, 3477), player.tile)
        assertEquals(8.5, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Can't walk across coal truck log without level`() {
        val player = createPlayer(Tile(2598, 3477))
        player.levels.set(Skill.Agility, 19)
        val log = GameObjects.find(Tile(2599, 3477), "coal_truck_log_balance")

        player.objectOption(log, "Walk-across")
        tick(2)

        assertTrue(player.containsMessage("You need at least 20 Agility"))
    }

    @Test
    fun `Walk west across ardougne log`() {
        val player = createPlayer(Tile(2602, 3336))
        player.levels.set(Skill.Agility, 33)
        val log = GameObjects.find(Tile(2601, 3336), "ardougne_log_balance_east")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2598, 3336), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walk east across ardougne log`() {
        val player = createPlayer(Tile(2598, 3336))
        player.levels.set(Skill.Agility, 33)
        val log = GameObjects.find(Tile(2599, 3336), "ardougne_log_balance_west")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2602, 3336), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @TestFactory
    fun `Fall off ardougne log and come ashore on the other side`() = listOf(
        Triple(Tile(2598, 3336), Tile(2599, 3336), "ardougne_log_balance_west") to Tile(2603, 3329),
        Triple(Tile(2602, 3336), Tile(2601, 3336), "ardougne_log_balance_east") to Tile(2598, 3329),
    ).map { (from, end) ->
        val (start, tile, log) = from
        dynamicTest("Fall off $log") {
            setRandom(object : Random() {
                override fun nextBits(bitCount: Int): Int = 255
            })
            val player = createPlayer(start)
            player.levels.set(Skill.Agility, 33)

            player.objectOption(GameObjects.find(tile, log), "Walk-across")
            tick(22)

            assertEquals(end, player.tile)
            assertEquals(2.0, player.experience.get(Skill.Agility))
        }
    }

    @Test
    fun `Can't walk across ardougne log without level`() {
        val player = createPlayer(Tile(2602, 3336))
        player.levels.set(Skill.Agility, 32)
        val log = GameObjects.find(Tile(2601, 3336), "ardougne_log_balance_east")

        player.objectOption(log, "Walk-across")
        tick(2)

        assertTrue(player.containsMessage("You need an Agility level of 33"))
    }

    @Test
    fun `Walk north across camelot log`() {
        val player = createPlayer(Tile(2722, 3592))
        player.levels.set(Skill.Agility, 48)
        val log = GameObjects.find(Tile(2722, 3593), "camelot_log_balance_south")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2722, 3596), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walk south across camelot log`() {
        val player = createPlayer(Tile(2722, 3596))
        player.levels.set(Skill.Agility, 48)
        val log = GameObjects.find(Tile(2722, 3595), "camelot_log_balance_north")

        player.objectOption(log, "Walk-across")
        tick(7)

        assertEquals(Tile(2722, 3592), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walk east across karamja log`() {
        setRandom(FakeRandom())
        val player = createPlayer(Tile(2906, 3049))
        val log = GameObjects.find(Tile(2907, 3049), "karamja_wooden_log")

        player.objectOption(log, "Cross")
        tick(7)

        assertEquals(Tile(2910, 3049), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Walk west across karamja log`() {
        setRandom(FakeRandom())
        val player = createPlayer(Tile(2910, 3049))
        val log = GameObjects.find(Tile(2909, 3049), "karamja_wooden_log")

        player.objectOption(log, "Cross")
        tick(7)

        assertEquals(Tile(2906, 3049), player.tile)
        assertEquals(4.0, player.experience.get(Skill.Agility))
    }

    @TestFactory
    fun `Fall off karamja log`() = listOf(
        Triple(Tile(2906, 3049), Tile(2907, 3049), Tile(2909, 3059)),
        Triple(Tile(2910, 3049), Tile(2909, 3049), Tile(2903, 3057)),
    ).map { (start, log, end) ->
        dynamicTest("Fall off log at $log") {
            setRandom(object : Random() {
                override fun nextBits(bitCount: Int): Int = 255
            })
            val player = createPlayer(start)

            player.objectOption(GameObjects.find(log, "karamja_wooden_log"), "Cross")
            tick(22)

            assertEquals(end, player.tile)
            assertEquals(2.0, player.experience.get(Skill.Agility))
            assertEquals(75, player.levels.get(Skill.Constitution))
        }
    }
}

package content.area.asgarnia.burthorpe.rogues_den

import FakeRandom
import WorldTest
import containsMessage
import itemOnObject
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class WallSafesTest : WorldTest() {

    private val tile = Tile(3055, 4970, 1)

    @Test
    fun `Can't crack a safe without the level`() {
        rolls(0)
        val (player, safe) = thief(level = 49)

        player.objectOption(safe, "Crack")
        tick(6)

        assertTrue(player.inventory.isEmpty())
        assertEquals(0.0, player.gained())
    }

    @Test
    fun `Can't crack a safe with a full inventory`() {
        rolls(0)
        val (player, safe) = thief()
        player.inventory.add("shark", 28)

        player.objectOption(safe, "Crack")
        tick(6)

        assertTrue(player.containsMessage("You don't have enough inventory space"))
        assertEquals(0.0, player.gained())
    }

    @Test
    fun `Crack a safe which closes again`() {
        rolls(0)
        val (player, safe) = thief()

        player.objectOption(safe, "Crack")
        tickIf { player.inventory.isEmpty() }

        assertEquals(10, player.inventory.count("coins"))
        assertEquals(70.0, player.gained())
        assertFalse(GameObjects.contains(safe))
        assertNotNull(GameObjects.findOrNull(tile, "roguesden_walldecor_safe_open"))

        tick(3)

        assertTrue(GameObjects.contains(safe))
        assertNull(GameObjects.findOrNull(tile, "roguesden_walldecor_safe_open"))
        assertEquals(10, player.inventory.count("coins"))
    }

    @Test
    fun `Keeps trying when the trap doesn't go off`() {
        rolls(255, 0, trap = 1)
        val (player, safe) = thief()

        player.objectOption(safe, "Crack")
        tick(5)
        assertTrue(player.inventory.isEmpty())
        tick(4)

        assertEquals(10, player.inventory.count("coins"))
        assertEquals(990, player.levels.get(Skill.Constitution))
        assertNull(GameObjects.findOrNull(tile, "roguesden_trap_floor_spikes"))
    }

    @Test
    fun `Failing sets off floor spikes`() {
        rolls(255, trap = 0)
        val (player, safe) = thief()

        player.objectOption(safe, "Crack")
        tick(12)

        assertEquals(970, player.levels.get(Skill.Constitution))
        assertTrue(player.inventory.isEmpty())
        assertEquals(0.0, player.gained())
        assertNotNull(GameObjects.findOrNull(tile, "roguesden_trap_floor_spikes"))
        assertTrue(GameObjects.contains(safe))
    }

    @Test
    fun `Stethoscope improves the chance of success`() {
        // Between the 83 and 104 needed at level 50
        rolls(95, trap = 0)
        val (player, safe) = thief()
        player.objectOption(safe, "Crack")
        tick(8)
        assertEquals(0.0, player.gained())

        player.inventory.add("stethoscope")
        player.itemOnObject(safe, player.inventory.indexOf("stethoscope"))
        tick(8)

        assertEquals(70.0, player.gained())
        assertTrue(player.inventory.contains("stethoscope"))
    }

    @Test
    fun `Searching floor spikes drains a thieving level`() {
        rolls(255, trap = 0)
        val (player, safe) = thief()
        player.objectOption(safe, "Crack")
        tick(8)
        val spikes = GameObjects.find(tile, "roguesden_trap_floor_spikes")

        player.objectOption(spikes, "Search")
        tick(2)

        assertEquals(49, player.levels.get(Skill.Thieving))
        assertEquals(tile, player.tile)
    }

    private fun thief(level: Int = 50): Pair<Player, GameObject> {
        val player = createPlayer(tile)
        player.experience.set(Skill.Thieving, Level.experience(level))
        player.levels.set(Skill.Thieving, level)
        player.experience.set(Skill.Constitution, Level.experience(99))
        player.levels.set(Skill.Constitution, 990)
        player["start_xp"] = player.experience.get(Skill.Thieving)
        return player to GameObjects.find(tile, "roguesden_walldecor_safe")
    }

    private fun Player.gained() = experience.get(Skill.Thieving) - this["start_xp", 0.0]

    /**
     * Success rolls in order, repeating the last one, and whether the trap goes off (0) on failing
     */
    private fun rolls(vararg success: Int, trap: Int = 0) {
        var index = 0
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = when (until) {
                256 -> success[index++.coerceAtMost(success.lastIndex)]
                2 -> trap
                else -> 0
            }

            override fun nextInt(from: Int, until: Int) = from
        })
    }
}

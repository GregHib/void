package content.area.troll_country.trollheim

import WorldTest
import containsMessage
import interfaceOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class TrollheimWildernessRocksTest : WorldTest() {

    @Test
    fun `Climb up first rocks`() {
        val player = createPlayer(Tile(2915, 3672))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2916, 3672), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(10)

        assertEquals(Tile(2918, 3672), player.tile)
    }

    @Test
    fun `Climb down first rocks`() {
        val player = createPlayer(Tile(2918, 3672))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2917, 3672), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(10)

        assertEquals(Tile(2915, 3672), player.tile)
    }

    @Test
    fun `Climb down second rocks`() {
        val player = createPlayer(Tile(2921, 3672))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2922, 3672), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(10)

        assertEquals(Tile(2924, 3673), player.tile)
    }

    @Test
    fun `Climb up second rocks`() {
        val player = createPlayer(Tile(2924, 3673))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2923, 3673), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(10)

        assertEquals(Tile(2921, 3672), player.tile)
    }

    @Test
    fun `Climb down into the wilderness after accepting the warning`() {
        val player = createPlayer(Tile(2946, 3678))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2947, 3678), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(3)
        player.interfaceOption("warning_trollheim_wilderness_entrance", "yes", "Yes")
        tick(10)

        assertEquals(Tile(2950, 3681), player.tile)
    }

    @Test
    fun `Stay at the top after declining the warning`() {
        val player = createPlayer(Tile(2946, 3678))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2947, 3678), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(3)
        player.interfaceOption("warning_trollheim_wilderness_entrance", "no", "No")
        tick(2)

        assertEquals(Tile(2946, 3678), player.tile)
        assertTrue(player.containsMessage("You decide not to climb down into the wilderness."))
    }

    @Test
    fun `Can't climb back up out of the wilderness`() {
        val player = createPlayer(Tile(2949, 3681))
        player.levels.set(Skill.Agility, 64)
        val rocks = GameObjects.find(Tile(2949, 3680), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(4)

        assertEquals(Tile(2949, 3681), player.tile)
        assertTrue(player.containsMessage("This looks just too dangerous to climb."))
    }

    @Test
    fun `Can't climb rocks without level`() {
        val player = createPlayer(Tile(2915, 3672))
        player.levels.set(Skill.Agility, 63)
        val rocks = GameObjects.find(Tile(2916, 3672), "trollheim_rocks_wilderness")

        player.objectOption(rocks, "Climb")
        tick(2)

        assertTrue(player.containsMessage("You need an Agility level of 64"))
    }
}

package content.skill.agility.shortcut

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class PaterdomusShortcutTest : WorldTest() {

    @Test
    fun `Squeeze south through north railing`() {
        val player = createPlayer(Tile(3425, 3484))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3425, 3483), "paterdomus_railing_north")

        player.objectOption(obj, "Squeeze-through")
        tick(8)

        assertEquals(Tile(3425, 3482), player.tile)
    }

    @Test
    fun `Squeeze north through north railing`() {
        val player = createPlayer(Tile(3425, 3482))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3425, 3483), "paterdomus_railing_north")

        player.objectOption(obj, "Squeeze-through")
        tick(8)

        assertEquals(Tile(3425, 3483), player.tile)
    }

    @Test
    fun `Climb up rocks`() {
        val player = createPlayer(Tile(3427, 3477))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3426, 3477), "paterdomus_rocks_east")

        player.objectOption(obj, "Climb")
        tick(8)

        assertEquals(Tile(3424, 3476), player.tile)
    }

    @Test
    fun `Climb down rocks`() {
        val player = createPlayer(Tile(3424, 3476))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3425, 3476), "paterdomus_rocks_west")

        player.objectOption(obj, "Climb")
        tick(8)

        assertEquals(Tile(3427, 3477), player.tile)
    }

    @Test
    fun `Squeeze west through west railing`() {
        val player = createPlayer(Tile(3424, 3476))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3424, 3476), "paterdomus_railing_west")

        player.objectOption(obj, "Squeeze-through")
        tick(8)

        assertEquals(Tile(3423, 3476), player.tile)
    }

    @Test
    fun `Squeeze east through west railing`() {
        val player = createPlayer(Tile(3423, 3476))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "completed"
        val obj = GameObjects.find(Tile(3424, 3476), "paterdomus_railing_west")

        player.objectOption(obj, "Squeeze-through")
        tick(8)

        assertEquals(Tile(3424, 3476), player.tile)
    }

    @Test
    fun `Can't use shortcut without level`() {
        val player = createPlayer(Tile(3423, 3476))
        player.levels.set(Skill.Agility, 64)
        player["priest_in_peril"] = "completed"
        val railing = GameObjects.find(Tile(3424, 3476), "paterdomus_railing_west")

        player.objectOption(railing, "Squeeze-through")
        tick(3)

        assertEquals(Tile(3423, 3476), player.tile)
        assertTrue(player.containsMessage("You need an Agility level of 65"))
    }

    @Test
    fun `Can't use shortcut without Priest in Peril`() {
        val player = createPlayer(Tile(3423, 3476))
        player.levels.set(Skill.Agility, 65)
        player["priest_in_peril"] = "unstarted"
        val railing = GameObjects.find(Tile(3424, 3476), "paterdomus_railing_west")

        player.objectOption(railing, "Squeeze-through")
        tick(3)

        assertEquals(Tile(3423, 3476), player.tile)
        assertTrue(player.containsMessage("You need to have completed Priest in Peril"))
    }
}

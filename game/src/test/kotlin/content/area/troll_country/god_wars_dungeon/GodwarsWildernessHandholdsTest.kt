package content.area.troll_country.god_wars_dungeon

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

class GodwarsWildernessHandholdsTest : WorldTest() {

    @Test
    fun `Climb down into the wilderness after accepting the warning`() {
        val player = createPlayer(Tile(2942, 3768))
        player.levels.set(Skill.Agility, 60)

        player.objectOption(GameObjects.find(Tile(2943, 3768), "godwars_wilderness_handholds_top"), "Climb")
        tick(3)
        player.interfaceOption("warning_godwars_wilderness_agility_route", "yes", "Yes")
        tick(12)

        assertEquals(Tile(2950, 3767), player.tile)
        assertEquals(0.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Stay on the ledge after declining the warning`() {
        val player = createPlayer(Tile(2942, 3768))
        player.levels.set(Skill.Agility, 60)

        player.objectOption(GameObjects.find(Tile(2943, 3768), "godwars_wilderness_handholds_top"), "Climb")
        tick(3)
        val tile = player.tile
        player.interfaceOption("warning_godwars_wilderness_agility_route", "no", "No")
        tick(5)

        assertEquals(tile, player.tile)
    }

    @Test
    fun `Can't climb down without level`() {
        val player = createPlayer(Tile(2942, 3768))
        player.levels.set(Skill.Agility, 59)

        player.objectOption(GameObjects.find(Tile(2943, 3768), "godwars_wilderness_handholds_top"), "Climb")
        tick(3)

        assertTrue(player.containsMessage("You need an Agility level of 60"))
    }

    @Test
    fun `Can't climb back up out of the wilderness`() {
        val player = createPlayer(Tile(2950, 3767))
        player.levels.set(Skill.Agility, 60)

        player.objectOption(GameObjects.find(Tile(2949, 3767), "godwars_wilderness_handholds_bottom"), "Climb")
        tick(3)

        assertTrue(player.containsMessage("The rocks are too steep to climb from this side."))
        assertEquals(Tile(2950, 3767), player.tile)
    }
}

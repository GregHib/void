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

class CrevicesTest : WorldTest() {

    @Test
    fun `Squeeze east through dwarven mine crevice`() {
        val player = createPlayer(Tile(3028, 9806))
        player.levels.set(Skill.Agility, 42)
        val crevice = GameObjects.find(Tile(3029, 9806), "crevice_dwarven_mine")

        player.objectOption(crevice, "Squeeze-through")
        tick(10)

        assertEquals(Tile(3035, 9806), player.tile)
    }

    @Test
    fun `Squeeze west through dwarven mine crevice`() {
        val player = createPlayer(Tile(3035, 9806))
        player.levels.set(Skill.Agility, 42)
        val crevice = GameObjects.find(Tile(3034, 9806), "crevice_dwarven_mine")

        player.objectOption(crevice, "Squeeze-through")
        tick(10)

        assertEquals(Tile(3028, 9806), player.tile)
    }

    @Test
    fun `Can't squeeze through dwarven mine crevice without level`() {
        val player = createPlayer(Tile(3028, 9806))
        player.levels.set(Skill.Agility, 41)
        val crevice = GameObjects.find(Tile(3029, 9806), "crevice_dwarven_mine")

        player.objectOption(crevice, "Squeeze-through")
        tick(3)

        assertEquals(Tile(3028, 9806), player.tile)
        assertTrue(player.containsMessage("You need an Agility level of 42"))
    }
}

package content.area.kandarin.yanille

import WorldTest
import containsMessage
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class WatchtowerTrellisTest : WorldTest() {

    @Test
    fun `Climb up the trellis`() {
        val player = createPlayer(Tile(2548, 3121))
        player.levels.set(Skill.Agility, 18)

        player.objectOption(GameObjects.find(Tile(2548, 3119), "watchtower_trellis"), "Climb-up")
        tick(6)

        assertEquals(Tile(2548, 3117, 1), player.tile)
        assertEquals(31.0, player.experience.get(Skill.Agility))
    }

    @Test
    fun `Can't climb up the trellis without level`() {
        val player = createPlayer(Tile(2548, 3119))
        player.levels.set(Skill.Agility, 17)

        player.objectOption(GameObjects.find(Tile(2548, 3119), "watchtower_trellis"), "Climb-up")
        tick(5)

        assertTrue(player.containsMessage("You need an Agility level of 18"))
        assertEquals(Tile(2548, 3119), player.tile)
    }
}

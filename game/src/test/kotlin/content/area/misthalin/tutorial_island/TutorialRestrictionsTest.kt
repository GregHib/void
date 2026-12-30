package content.area.misthalin.tutorial_island

import WorldTest
import containsMessage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.type.Tile

class TutorialRestrictionsTest : WorldTest() {

    @Test
    fun `Constitution stays at level 10 during the tutorial`() {
        val player = createPlayer(Tile(3088, 3126)) { it["tutorial_stage"] = 21 }

        player.exp(Skill.Constitution, 5000.0)

        assertEquals(100, player.levels.getMax(Skill.Constitution))
    }

    @Test
    fun `Other skills stay at level 3 during the tutorial`() {
        val player = createPlayer(Tile(3088, 3126)) { it["tutorial_stage"] = 21 }

        player.exp(Skill.Mining, 5000.0)

        assertEquals(3, player.levels.getMax(Skill.Mining))
    }

    @Test
    fun `Constitution below level 10 is restored on login`() {
        val player = createPlayer(Tile(3221, 3218)) {
            it.experience.set(Skill.Constitution, 0.0)
            it.levels.set(Skill.Constitution, 10)
            it["skip_level_up"] = false
            it["xp_counter"] = 0
        }

        assertFalse(player.containsMessage("You've just advanced"))
        assertEquals(0, player["xp_counter", 0])
        assertEquals(100, player.levels.get(Skill.Constitution))
        assertEquals(100, player.levels.getMax(Skill.Constitution))
        assertEquals(1154.0, player.experience.get(Skill.Constitution))
    }
}

package content.bot.behaviour

import WorldTest
import content.bot.behaviour.action.BotInteractObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.type.Tile

class BotGameWorldTest : WorldTest() {

    @Test
    fun `Routes use the shortcut beside the player when the far side is a long walk`() {
        val log = logCrossing(Tile(2597, 3336), "ardougne_north_bank", agility = 33)
        assertEquals("ardougne_log_balance_west", log)
    }

    @Test
    fun `Routes cross back using the near end of the shortcut`() {
        val log = logCrossing(Tile(2604, 3336), "ardougne_deep_wilderness_lever", agility = 33)
        assertEquals("ardougne_log_balance_east", log)
    }

    @Test
    fun `Routes walk around when the shortcut can't be used`() {
        assertNull(logCrossing(Tile(2597, 3336), "ardougne_north_bank", agility = 32))
    }

    private fun logCrossing(tile: Tile, area: String, agility: Int): String? {
        val player = createPlayer(tile)
        player.experience.set(Skill.Agility, Level.experience(Skill.Agility, agility))
        val world = BotGameWorld()
        val route = mutableListOf<Int>()
        assertTrue(world.find(player, route, area))
        return route.flatMap { world.actions(it) ?: emptyList() }
            .filterIsInstance<BotInteractObject>()
            .firstOrNull { it.id.startsWith("ardougne_log_balance") }?.id
    }
}

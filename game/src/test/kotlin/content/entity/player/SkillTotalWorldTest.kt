package content.entity.player

import WorldTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.network.LoginRefusal
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class SkillTotalWorldTest : WorldTest() {

    /**
     * 25 skills including Constitution, which is counted in tenths
     */
    private fun player(total: Int): Player {
        val player = createPlayer()
        var remaining = total - 25
        for (skill in Skill.all) {
            val level = 1 + remaining.coerceAtMost(98)
            remaining -= level - 1
            player.experience.set(skill, Level.experience(skill, if (skill == Skill.Constitution) level * 10 else level))
        }
        assertEquals(0, remaining)
        return player
    }

    @Test
    fun `Total level has to be high enough to log in`() {
        settings["world.skillTotal"] = "1000"
        assertEquals(LoginRefusal.SKILL_TOTAL_1000, Spawn.login(player(999)))
        assertNull(Spawn.login(player(1000)))

        settings["world.skillTotal"] = "1500"
        assertEquals(LoginRefusal.SKILL_TOTAL_1500, Spawn.login(player(1499)))
        assertNull(Spawn.login(player(1500)))
    }

    @Test
    fun `Admins can always log in`() {
        settings["world.skillTotal"] = "1500"
        val player = player(200)
        player.rights = PlayerRights.Admin
        assertNull(Spawn.login(player))
    }

    @Test
    fun `Anyone can log in to other worlds`() {
        assertNull(Spawn.login(createPlayer()))
    }

    @Test
    fun `Totals the client has no message for aren't allowed`() {
        settings["world.skillTotal"] = "1250"
        assertThrows<IllegalArgumentException> { SkillTotalWorld() }
    }
}

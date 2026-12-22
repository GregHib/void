package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.hit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile

class GluttonousBehemothTest : WorldTest() {

    private val spawn = Tile(229, 5002)

    @Test
    fun `Eats the carcass once when below half health`() {
        val player = createPlayer(Tile(238, 4994))
        val behemoth = createNPC("rand_survival_boss_10", spawn)
        val max = behemoth.levels.getMax(Skill.Constitution)
        behemoth.levels.set(Skill.Constitution, max / 2)

        player.hit(behemoth, offensiveType = "magic", damage = 10, delay = 0)
        tick(60)

        assertEquals(Tile(228, 5002), behemoth.tile)
        val healed = behemoth.levels.get(Skill.Constitution)
        assertTrue(healed > max * 9 / 10)

        behemoth.levels.set(Skill.Constitution, max / 2)
        player.hit(behemoth, offensiveType = "magic", damage = 10, delay = 0)
        tick(30)
        assertTrue(behemoth.levels.get(Skill.Constitution) <= max / 2)
    }

    @Test
    fun `Can't eat while a player is in the way`() {
        val player = createPlayer(Tile(228, 5003))
        player.levels.set(Skill.Constitution, 9900)
        val behemoth = createNPC("rand_survival_boss_1", spawn)
        val max = behemoth.levels.getMax(Skill.Constitution)
        behemoth.levels.set(Skill.Constitution, max / 2)

        player.hit(behemoth, offensiveType = "magic", damage = 10, delay = 0)
        tick(20)

        assertTrue(behemoth.levels.get(Skill.Constitution) < max / 2)
    }
}

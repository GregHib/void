package content.skill.dungeoneering.boss

import WorldTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class WarpedGulegaTest : WorldTest() {

    @Test
    fun `Standing in the tentacles leaves one life point`() {
        setRandom(Random(1))
        val player = player(Tile(216, 5508))
        createNPC("rand_warp_gulega_15", Tile(214, 5511))

        tickIf(200) {
            if (player.levels.get(Skill.Constitution) in 100..5000) {
                player.levels.set(Skill.Constitution, 9900)
            }
            player.levels.get(Skill.Constitution) >= 100
        }

        assertEquals(1, player.levels.get(Skill.Constitution))
    }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

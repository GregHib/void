package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class ShadowForgerIhlakhizanTest : WorldTest() {

    private val spawn = Tile(230, 5126)

    @Test
    fun `Attacks from a distance without moving`() {
        setRandom(Random(1))
        val player = createPlayer(Tile(232, 5122))
        player.levels.set(Skill.Constitution, 9900)
        val boss = createNPC("rand_shadow_forger_14", spawn)
        boss.interactPlayer(player, "Attack")

        tick(50)

        assertEquals(spawn, boss.tile)
        assertTrue(player.levels.get(Skill.Constitution) < 9900)
    }

    @Test
    fun `Death leaves body behind and breaks pillars`() {
        val player = createPlayer(Tile(227, 5122))
        val boss = createNPC("rand_shadow_forger_1", spawn)

        boss.directHit(player, 100_000)
        tick(2)

        assertNotNull(GameObjects.findOrNull(spawn, "ihlakhizan_dead"))
        for (pillar in listOf(Tile(229, 5125), Tile(229, 5130), Tile(234, 5125), Tile(234, 5130))) {
            assertNotNull(GameObjects.findOrNull(pillar, "pillar_106"))
        }
        tick(12)
        assertNotNull(GameObjects.findOrNull(spawn, "ihlakhizan_dead_loop"))
    }
}

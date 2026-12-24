package content.minigame.barrows

import WorldTest
import content.entity.combat.hit.directHit
import content.entity.effect.toxin.poison
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BarrowsBrotherLifecycleTest : WorldTest() {

    @Test
    fun `Poison damage doesn't keep an idle brother spawned`() {
        val player = createPlayer(Tile(3200, 3200))
        val brother = createBrother()
        val health = brother.levels.get(Skill.Constitution)

        player.poison(brother, 100)
        tick(BarrowsBrotherLifecycle.IDLE_TICKS + 2)

        assertTrue(brother.levels.get(Skill.Constitution) < health)
        assertNull(NPCs.indexed(brother.index))
    }

    @Test
    fun `Combat damage keeps a brother spawned`() {
        val player = createPlayer(Tile(3200, 3200))
        val brother = createBrother()

        tick(BarrowsBrotherLifecycle.IDLE_TICKS / 2)
        brother.directHit(player, 10, "melee")
        tick(BarrowsBrotherLifecycle.IDLE_TICKS / 2 + 2)

        assertNotNull(NPCs.indexed(brother.index))
    }

    private fun createBrother(): NPC = createNPC("dharok_the_wretched", Tile(3300, 3300)) {
        it.despawn(BarrowsBrotherLifecycle.IDLE_TICKS)
    }
}

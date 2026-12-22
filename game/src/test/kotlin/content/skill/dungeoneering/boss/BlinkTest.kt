package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.entity.combat.hit.hit
import content.skill.dungeoneering.dungeonRoomBounds
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class BlinkTest : WorldTest() {

    @Test
    fun `Raised pillars stop him until he gives up running`() {
        setRandom(Random(1))
        val player = player(Tile(200, 5512))
        val blink = createNPC("rand_blink_14", Tile(195, 5510))
        val max = blink.levels.getMax(Skill.Constitution)
        tick(3)
        assertEquals("rand_blink_innactive", blink.transformId)
        assertEquals(0, player.hit(blink, offensiveType = "magic", damage = 100))

        for (phase in 1..4) {
            tickIf(400) {
                player.levels.set(Skill.Constitution, 9900)
                block(blink)
                blink["blink_phase", 0] < phase
            }
            assertTrue(!blink.hide && !blink.transformed)
            assertTrue(blink.tile in blink.dungeonRoomBounds())
        }

        assertEquals(max * 40 / 100, blink.levels.get(Skill.Constitution))
        tick(50)
        assertTrue(!blink.transformed)
        blink.directHit(player, max)
        tick(3)
        assertTrue(blink.levels.get(Skill.Constitution) <= 0)
    }

    @Test
    fun `Only one pillar can be raised and the broken one never does`() {
        val player = createPlayer(Tile(194, 5516))
        createNPC("rand_blink_1", Tile(195, 5510))
        player.objectOption(GameObjects.find(Tile(195, 5516), "blink_pillar_sunken_63"), "Raise")
        tick(2)
        assertTrue(player.containsMessage("This pillar seems to be broken, and will not rise."))

        player.tele(198, 5512)
        player.objectOption(GameObjects.find(Tile(198, 5513), "blink_pillar_sunken_65"), "Raise")
        tick(2)
        assertTrue(GameObjects.findOrNull(Tile(198, 5513), "pillar_65") != null)
        player.tele(198, 5511)
        player.objectOption(GameObjects.find(Tile(198, 5510), "blink_pillar_sunken_63"), "Raise")
        tick(2)
        assertTrue(player.containsMessage("The mechanism will not respond while the other pillar is raised."))
        tick(7)
        assertTrue(GameObjects.findOrNull(Tile(198, 5513), "pillar_65") == null)
    }

    /**
     * Raises the pillar at the end of the lane Blink is running along
     */
    private fun block(blink: NPC) {
        if (!blink["blink_running", false] || blink["blink_tick", 0] != 0) {
            return
        }
        val end: Tile = blink["blink_end"] ?: return
        val x = if (end.y == blink.tile.y) 201 else end.x
        val y = if (end.y == blink.tile.y) end.y else 5510
        for (id in 63..65) {
            val pillar = GameObjects.findOrNull(Tile(x, y), "blink_pillar_sunken_$id") ?: continue
            pillar.replace("pillar_$id", ticks = 7)
        }
    }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

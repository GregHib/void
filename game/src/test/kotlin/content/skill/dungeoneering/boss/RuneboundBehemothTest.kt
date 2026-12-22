package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.entity.combat.hit.hit
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class RuneboundBehemothTest : WorldTest() {

    private val spawn = Tile(213, 5397)

    @Test
    fun `Crystals temporarily disable protection`() {
        val crystals = listOf(
            Triple(Tile(210, 5405), "runebound_melee_crystal", "slash"),
            Triple(Tile(210, 5394), "runebound_magic_crystal", "magic"),
            Triple(Tile(221, 5400), "runebound_range_crystal", "range"),
        )
        for ((tile, id, style) in crystals) {
            val player = createPlayer(tile.addY(-1))
            val behemoth = createNPC("rand_oclt_runed_behemoth_me1ma1ra1_01", spawn)
            assertEquals(0, player.hit(behemoth, offensiveType = style, damage = 10))

            player.objectOption(GameObjects.find(tile, id), "Deactivate")
            tick(2)

            assertEquals(10, player.hit(behemoth, offensiveType = style, damage = 10))
            assertTrue(GameObjects.findOrNull(tile, "${id}_inactive") != null)
            tick(20)
            assertEquals(0, player.hit(behemoth, offensiveType = style, damage = 10))
            tick(20)
            assertTrue(GameObjects.findOrNull(tile, id) != null)
            NPCs.remove(behemoth)
            tick(2)
        }
    }

    @Test
    fun `Tramples players stood underneath`() {
        val player = createPlayer(Tile(212, 5397))
        player.levels.set(Skill.Constitution, 9900)
        val behemoth = createNPC("rand_oclt_runed_behemoth_me1ma1ra1_15", spawn)
        player.npcOption(behemoth, "Attack")
        tick(3)
        player.tele(spawn.add(2, 2))
        tick(5)

        assertTrue(player.containsMessage("The beast tramples you."))
        assertTrue(player.tile !in behemoth.tile.toCuboid(behemoth.size, behemoth.size))
    }
}

package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class FleshSpoilerHaasghenahkTest : WorldTest() {

    @Test
    fun `Core releases spawns which die with it`() {
        setRandom(Random(1))
        val player = player(Tile(200, 5394))
        val body = createNPC("rand_oclt_eyesplosion_mobile_15", Tile(198, 5398))
        body.directHit(player, 100_000)
        tick(12)

        val core = npcs(player, "static").single()
        assertEquals(5, npcs(player, "add").size)
        assertTrue(npcs(player, "mobile").isEmpty())
        val tile = core.tile
        tickIf(20) { player.levels.get(Skill.Constitution) >= 9900 }
        assertEquals(tile, core.tile)

        core.directHit(player, 100_000)
        tick(12)
        assertTrue(npcs(player, "add").isEmpty())
    }

    private fun npcs(player: Player, type: String): List<NPC> = player.dungeonRoomBounds().toZones(0).flatMap { NPCs.at(it) }.filter { it.id.startsWith("rand_oclt_eyesplosion_$type") }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

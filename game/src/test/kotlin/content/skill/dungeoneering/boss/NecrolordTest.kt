package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class NecrolordTest : WorldTest() {

    private val spawn = Tile(247, 5388)

    @Test
    fun `Raises skeletons which are removed on death`() {
        setRandom(Random(1))
        val player = player(Tile(247, 5380))
        val necrolord = createNPC("rand_oclt_necrolord_15", spawn)
        necrolord.levels.set(Skill.Constitution, 1_000_000)

        tickIf(200) {
            player.levels.set(Skill.Constitution, 9900)
            skeletons(necrolord).isEmpty()
        }
        assertEquals("rand_oclt_necrolord_add_15", skeletons(necrolord).first().id)
        tickIf(20) { skeletons(necrolord).none { it.tile.distanceTo(player.tile) <= 1 } }
        assertEquals(spawn, necrolord.tile)

        necrolord.directHit(player, 2_000_000)
        tick(3)
        assertTrue(skeletons(necrolord).isEmpty())
    }

    private fun skeletons(necrolord: NPC) = necrolord.dungeonRoomBounds().toZones(0).flatMap { NPCs.at(it) }.filter { it.id.startsWith("rand_oclt_necrolord_add_") }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

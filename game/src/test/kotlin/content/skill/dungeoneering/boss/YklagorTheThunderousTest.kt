package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class YklagorTheThunderousTest : WorldTest() {

    private val spawn = Tile(213, 5382)

    @Test
    fun `Impervious until the mages are killed`() {
        setRandom(Random(1))
        val player = player(Tile(215, 5379))
        val yklagor = createNPC("rand_oclt_demon_15", spawn)
        tick(2)
        assertEquals(8, mages(yklagor).size)

        player.npcOption(yklagor, "Attack")
        tick(3)
        assertTrue(player.containsMessage("Yk'Lagor is currently impervious to attacks!"))

        for (mage in mages(yklagor)) {
            mage.directHit(player, 10_000)
        }
        player.tele(215, 5377)
        tickIf(40) { !player.containsMessage("Yk'Lagor sees you and pulls you closer") }
        assertEquals(1, player.tile.distanceTo(yklagor.tile, yklagor.size, yklagor.size))

        player.levels.set(Skill.Constitution, 9900)
        for (skill in listOf(Skill.Attack, Skill.Strength)) {
            player.levels.set(skill, 999)
        }
        player.npcOption(yklagor, "Attack")
        tickIf(60) { yklagor.levels.get(Skill.Constitution) == yklagor.levels.getMax(Skill.Constitution) }
    }

    private fun mages(yklagor: NPC) = yklagor.dungeonRoomBounds().toZones(0).flatMap { NPCs.at(it) }.filter { it.id.startsWith("rand_oclt_demon_mage_") }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

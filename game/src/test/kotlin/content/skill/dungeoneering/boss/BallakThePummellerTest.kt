package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.entity.combat.hit.directHit
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.prayer.PrayerConfigs
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class BallakThePummellerTest : WorldTest() {

    @Test
    fun `Knocks off protection prayers and opens portals`() {
        setRandom(Random(1))
        val player = player(Tile(215, 5140))
        val ballak = createNPC("rand_war_demon_14", Tile(213, 5141))
        ballak.levels.set(Skill.Constitution, 1_000_000)
        val defence = ballak.levels.get(Skill.Defence)
        player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_melee")
        player.npcOption(ballak, "Attack")

        tickIf(200) {
            player.levels.set(Skill.Constitution, 9900)
            player.levels.set(Skill.Prayer, 99)
            portals(ballak) == 0 || !player.containsMessage("You've been injured and can't use protection prayers!")
        }

        assertEquals(3, portals(ballak))
        assertFalse(player.containsVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_melee"))
        assertTrue(ballak.levels.get(Skill.Defence) != defence)

        ballak.directHit(player, 2_000_000)
        tick(3)
        assertEquals(0, portals(ballak))
    }

    private fun portals(ballak: NPC) = ballak.dungeonRoomBounds().count { GameObjects.findOrNull(it, "rand_war_demon_portal") != null }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

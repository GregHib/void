package content.skill.dungeoneering.boss

import WorldTest
import containsMessage
import content.skill.dungeoneering.dungeonRoomBounds
import content.skill.prayer.PrayerConfigs
import interfaceOption
import npcOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class HobgoblinGeomancerTest : WorldTest() {

    @Test
    fun `Disables prayers and teleports`() {
        setRandom(Random(1))
        val player = player(Tile(200, 5124))
        val geomancer = createNPC("rand_hobgoblin_shaman_14", Tile(200, 5128))
        geomancer.levels.set(Skill.Constitution, 1_000_000)
        player.npcOption(geomancer, "Attack")
        val room = geomancer.dungeonRoomBounds()
        var teleported = false
        var previous = geomancer.tile

        tickIf(400) {
            if (!player.hasClock("geomancer_prayer_block")) {
                player.levels.set(Skill.Prayer, 99)
                player.addVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic")
            }
            player.levels.set(Skill.Constitution, 9900)
            teleported = teleported || previous.distanceTo(geomancer.tile) > 2
            previous = geomancer.tile
            assertTrue(geomancer.tile in room)
            !teleported || !player.hasClock("geomancer_prayer_block")
        }

        assertTrue(teleported)
        assertFalse(player.containsVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic"))
        assertTrue(player.containsMessage("Your prayers have been disabled."))
        // Prayers can't be turned back on
        player.levels.set(Skill.Prayer, 99)
        player.interfaceOption("prayer_list", "regular_prayers", "Activate", slot = 17, optionIndex = 0)
        tick()
        assertFalse(player.containsVarbit(PrayerConfigs.ACTIVE_PRAYERS, "protect_from_magic"))
    }

    private fun player(tile: Tile) = createPlayer(tile) {
        it["in_multi_combat"] = true
        it.levels.set(Skill.Constitution, 9900)
    }.also { it.levels.set(Skill.Constitution, 9900) }
}

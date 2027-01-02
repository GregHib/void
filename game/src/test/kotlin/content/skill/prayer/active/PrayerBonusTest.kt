package content.skill.prayer.active

import WorldTest
import content.skill.prayer.Prayer
import content.skill.prayer.PrayerConfigs.PRAYERS
import content.skill.prayer.praying
import content.skill.prayer.setDrain
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.data.definition.PrayerDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.transact.operation.ClearItem.clear
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot

internal class PrayerBonusTest : WorldTest() {

    private val skills = listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Ranged, Skill.Magic)

    @TestFactory
    fun `Levels return to normal after a prayer is turned off`() = get<PrayerDefinitions>().definitions.filterValues { it.bonuses.isNotEmpty() }.map { (prayer, definition) ->
        dynamicTest(prayer) {
            val player = createPlayer(prayer = if (definition.isCurse) "curses" else "normal")

            toggle(player, prayer)
            assertTrue(player.praying(prayer))
            toggle(player, prayer)
            assertFalse(player.praying(prayer))

            for (skill in skills) {
                assertEquals(99, modified(player, skill), skill.name)
                assertEquals(99, modified(player, skill, accuracy = true), skill.name)
            }
        }
    }

    @Test
    fun `Switching prayers only leaves the bonus of the active one`() {
        val player = createPlayer(prayer = "normal")
        player.levels.set(Skill.Strength, 110)

        toggle(player, "ultimate_strength")
        toggle(player, "ultimate_strength")
        toggle(player, "superhuman_strength")

        assertEquals(121, modified(player, Skill.Strength))
    }

    @Test
    fun `Amulet of zealots doesn't remove levels after a prayer is turned off`() {
        val player = createPlayer(prayer = "normal")
        player.equipment.set(EquipSlot.Amulet.index, "amulet_of_zealots")

        toggle(player, "ultimate_strength")
        toggle(player, "ultimate_strength")

        assertEquals(99, modified(player, Skill.Strength))
    }

    @TestFactory
    fun `Amulet of zealots adds five percent to prayers for a single stat`() = listOf(
        Triple("burst_of_strength", Skill.Strength, 108),
        Triple("ultimate_strength", Skill.Strength, 118),
        Triple("steel_skin", Skill.Defence, 118),
        Triple("eagle_eye", Skill.Ranged, 118),
        Triple("mystic_might", Skill.Magic, 118),
        Triple("leech_attack", Skill.Attack, 108),
        Triple("piety", Skill.Strength, 121),
        Triple("chivalry", Skill.Attack, 113),
        Triple("rigour", Skill.Ranged, 118),
        Triple("augury", Skill.Magic, 123),
        Triple("turmoil", Skill.Strength, 121),
    ).map { (prayer, skill, expected) ->
        dynamicTest(prayer) {
            val player = createPlayer(prayer = if (get<PrayerDefinitions>().get(prayer).isCurse) "curses" else "normal")
            player.equipment.set(EquipSlot.Amulet.index, "amulet_of_zealots")

            toggle(player, prayer)
            assertTrue(player.praying(prayer))

            assertEquals(expected, modified(player, skill, accuracy = true))
        }
    }

    @Test
    fun `Amulet of zealots only counts while worn`() {
        val player = createPlayer(prayer = "normal")
        toggle(player, "ultimate_strength")
        assertEquals(113, modified(player, Skill.Strength))

        player.equipment.set(EquipSlot.Amulet.index, "amulet_of_zealots")
        assertEquals(118, modified(player, Skill.Strength))
        assertEquals(99, modified(player, Skill.Attack))

        player.equipment.transaction { clear(EquipSlot.Amulet.index) }
        assertEquals(113, modified(player, Skill.Strength))
    }

    @Test
    fun `Amulet of zealots follows the active prayer when switching`() {
        val player = createPlayer(prayer = "normal")
        player.equipment.set(EquipSlot.Amulet.index, "amulet_of_zealots")

        toggle(player, "superhuman_strength")
        toggle(player, "ultimate_strength")
        assertEquals(118, modified(player, Skill.Strength))

        toggle(player, "augury")
        assertEquals(99, modified(player, Skill.Strength))
        assertEquals(123, modified(player, Skill.Magic))

        toggle(player, "mystic_might")
        assertEquals(118, modified(player, Skill.Magic))
        assertEquals(99, modified(player, Skill.Defence))
    }

    @Test
    fun `Fifteen percent of a boosted level isn't rounded down`() {
        val player = createPlayer(prayer = "normal")
        player.levels.set(Skill.Strength, 100)

        toggle(player, "ultimate_strength")

        assertEquals(115, modified(player, Skill.Strength))
    }

    @Test
    fun `Every leeched level counts`() {
        val player = createPlayer(prayer = "curses")

        for (leech in 0..4) {
            player["leech_strength"] = leech
            assertEquals(99 + leech, modified(player, Skill.Strength))
        }
    }

    @Test
    fun `Drained npc levels aren't rounded too low`() {
        val npc = createNPC("giant_rat")
        npc.setDrain(Skill.Attack, value = 10, base = 20)

        assertEquals(63, Prayer.effectiveLevelModifier(npc, Skill.Attack, false, 90))
    }

    private fun createPlayer(prayer: String): Player {
        val player = createPlayer()
        for (skill in skills + Skill.Prayer) {
            player.experience.set(skill, Level.experience(99))
            player.levels.set(skill, 99)
        }
        player[PRAYERS] = prayer
        return player
    }

    private fun toggle(player: Player, prayer: String) {
        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = get<PrayerDefinitions>().get(prayer).index)
        tick()
    }

    private fun modified(player: Player, skill: Skill, accuracy: Boolean = false) = Prayer.effectiveLevelModifier(player, skill, accuracy, player.levels.get(skill))
}

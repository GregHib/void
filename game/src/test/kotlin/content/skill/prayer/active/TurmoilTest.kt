package content.skill.prayer.active

import WorldTest
import content.entity.combat.inCombat
import content.skill.prayer.Prayer
import content.skill.prayer.PrayerConfigs
import content.skill.prayer.PrayerConfigs.ACTIVE_CURSES
import content.skill.prayer.PrayerConfigs.QUICK_CURSES
import content.skill.prayer.praying
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import playerOption
import walk
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.type.Tile

internal class TurmoilTest : WorldTest() {

    @Test
    fun `Bonuses follow the target's levels`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))
        assertBonuses(player, attack = 14, strength = 9, defence = 14)

        fight(player, fighter(emptyTile.addX(1), level = 60))
        assertBonuses(player, attack = 9, strength = 6, defence = 9)
    }

    @Test
    fun `Bonuses end with the fight while turmoil stays on`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))

        leaveCombat(player)

        assertBonuses(player, 0, 0, 0)
        assertTrue(player.praying("turmoil"))
    }

    @Test
    fun `Turning turmoil on after a fight only gives the base bonuses`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))
        leaveCombat(player)

        toggle(player)
        toggle(player)

        assertTrue(player.praying("turmoil"))
        assertBonuses(player, 0, 0, 0)
    }

    @Test
    fun `Bonuses are kept when turmoil is turned off and on during a fight`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))

        toggle(player)
        tick()
        assertFalse(player.praying("turmoil"))
        assertEquals(99, Prayer.effectiveLevelModifier(player, Skill.Strength, false, 99))

        toggle(player)
        assertBonuses(player, 14, 9, 14)
        assertEquals(130, Prayer.effectiveLevelModifier(player, Skill.Strength, false, 99))
    }

    @Test
    fun `Bonuses end when turmoil is turned off with quick prayers and the fight ends`() {
        val player = fighter()
        player.addVarbit(QUICK_CURSES, "turmoil")
        player.clear(ACTIVE_CURSES)
        player.interfaceOption("prayer_orb", "orb", "Turn Quick Prayers On")
        fight(player, fighter(emptyTile.addY(1)))
        assertBonuses(player, 14, 9, 14)

        player.interfaceOption("prayer_orb", "orb", "Turn Quick Prayers On")
        leaveCombat(player)

        assertFalse(player.praying("turmoil"))
        assertBonuses(player, 0, 0, 0)
    }

    @Test
    fun `Bonuses end on death`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertFalse(player.praying("turmoil"))
        assertBonuses(player, 0, 0, 0)
    }

    @Test
    fun `Leech bonuses count again after turmoil is turned off`() {
        val player = fighter()
        fight(player, fighter(emptyTile.addY(1)))
        player["leech_strength"] = 5

        toggle(player)

        assertEquals(104, Prayer.effectiveLevelModifier(player, Skill.Strength, false, 99))
    }

    private fun fighter(tile: Tile = emptyTile, level: Int = 99): Player {
        val player = createPlayer(tile)
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Constitution, Skill.Prayer)) {
            player.experience.set(skill, Level.experience(level))
            player.levels.set(skill, player.levels.getMax(skill))
        }
        player["in_pvp"] = true
        player.options.set(1, "Attack")
        player[PrayerConfigs.PRAYERS] = "curses"
        if (level == 99) {
            toggle(player)
        }
        return player
    }

    private fun toggle(player: Player) {
        player.interfaceOption("prayer_list", "regular_prayers", optionIndex = 0, slot = 19)
    }

    private fun fight(player: Player, target: Player) {
        player.playerOption(target, "Attack")
        tickIf(limit = 20) { !target.hasClock("under_attack") }
    }

    private fun leaveCombat(player: Player) {
        player.walk(player.tile.addX(5))
        tickIf(limit = 20) { player.inCombat }
        tick(2)
    }

    private fun assertBonuses(player: Player, attack: Int, strength: Int, defence: Int) {
        assertEquals(attack, player["turmoil_attack_bonus", 0])
        assertEquals(strength, player["turmoil_strength_bonus", 0])
        assertEquals(defence, player["turmoil_defence_bonus", 0])
    }
}

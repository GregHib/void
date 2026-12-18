package content.skill.prayer.active

import WorldTest
import content.entity.combat.hit.hit
import content.skill.prayer.PrayerConfigs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item

internal class SoulSplitTest : WorldTest() {

    @Test
    fun `Soul split heals a fifth of the damage dealt to a monster`() {
        val player = cursedPlayer()
        val npc = createNPC("hill_giant", emptyTile.addY(1))
        npc.huntMode = ""
        val before = player.levels.get(Skill.Constitution)

        player.hit(npc, Item("abyssal_whip"), "melee", damage = 100)
        tick(5)

        assertEquals(before + 20, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Soul split heals two fifths of the damage dealt to a player and drains their prayer`() {
        val player = cursedPlayer()
        val target = createPlayer(emptyTile.addY(1))
        target.experience.set(Skill.Constitution, Level.experience(99))
        target.levels.set(Skill.Constitution, 990)
        target.experience.set(Skill.Prayer, Level.experience(99))
        target.levels.set(Skill.Prayer, 50)
        val before = player.levels.get(Skill.Constitution)

        player.hit(target, Item("abyssal_whip"), "melee", damage = 100)
        tick(5)

        assertEquals(before + 40, player.levels.get(Skill.Constitution))
        assertEquals(48, target.levels.get(Skill.Prayer))
    }

    @Test
    fun `Every hit landing together is healed from`() {
        val player = cursedPlayer()
        val npc = createNPC("hill_giant", emptyTile.addY(1))
        npc.huntMode = ""
        val before = player.levels.get(Skill.Constitution)

        repeat(2) {
            player.hit(npc, Item("abyssal_whip"), "melee", damage = 100)
        }
        tick(5)

        assertEquals(before + 40, player.levels.get(Skill.Constitution))
    }

    private fun cursedPlayer(): Player {
        val player = createPlayer(emptyTile)
        player.experience.set(Skill.Constitution, Level.experience(99))
        player.levels.set(Skill.Constitution, 500)
        player.experience.set(Skill.Prayer, Level.experience(99))
        player.levels.set(Skill.Prayer, 99)
        player[PrayerConfigs.PRAYERS] = "curses"
        player.addVarbit(PrayerConfigs.ACTIVE_CURSES, "soul_split")
        return player
    }
}

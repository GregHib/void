package content.minigame.soul_wars

import WorldTest
import interfaceOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class SoulWarsRewardsTest : WorldTest() {

    @Test
    fun `Experience per zeal follows the level squared over six hundred`() {
        val player = shopper(zeal = 10)
        player.experience.set(Skill.Attack, Level.experience(99))
        player.experience.set(Skill.Prayer, Level.experience(50))

        player.interfaceOption("soul_wars_rewards", "prayer", "Buy-1")
        tick()

        // floor(50 * 50 / 600) * 270
        assertEquals(Level.experience(50) + 1080.0, player.experience.get(Skill.Prayer))
        assertEquals(9, player["zeal", 0])
    }

    @Test
    fun `Buying a hundred at once gives a tenth more`() {
        val player = shopper(zeal = 100)
        player.experience.set(Skill.Attack, 13_034_431.0)

        player.interfaceOption("soul_wars_rewards", "attack", "Buy-100")
        tick()

        // floor(99 * 99 / 600) * 525 = 8400 each
        assertEquals(13_034_431.0 + 8400 * 110, player.experience.get(Skill.Attack))
        assertEquals(0, player["zeal", 0])
    }

    @Test
    fun `Nothing is sold below level twenty five`() {
        val player = shopper(zeal = 5)

        player.interfaceOption("soul_wars_rewards", "strength", "Buy-1")
        tick()

        assertEquals(5, player["zeal", 0])
    }

    @Test
    fun `Constitution experience goes by level rather than life points`() {
        val player = shopper(zeal = 2)
        player.experience.set(Skill.Constitution, 13_034_431.0)

        player.interfaceOption("soul_wars_rewards", "constitution", "Buy-1")
        tick()

        assertEquals(13_034_431.0 + 8400, player.experience.get(Skill.Constitution))
        assertEquals(1, player["zeal", 0])
    }

    @Test
    fun `Constitution experience isn't sold at level ten`() {
        val player = shopper(zeal = 5)

        player.interfaceOption("soul_wars_rewards", "constitution", "Buy-1")
        tick()

        assertEquals(5, player["zeal", 0])
    }

    @Test
    fun `Slayer experience follows its own curve`() {
        val player = shopper(zeal = 2)
        player.experience.set(Skill.Slayer, 13_034_431.0)

        player.interfaceOption("soul_wars_rewards", "slayer", "Buy-1")
        tick()

        assertEquals(13_034_431.0 + 1305, player.experience.get(Skill.Slayer))
    }

    @Test
    fun `Charm bundles grow with combat level`() {
        val player = shopper(zeal = 8)
        player.combatLevel = 138

        player.interfaceOption("soul_wars_rewards", "gold_charm", "Buy")
        tick()

        assertEquals(53, player.inventory.count("gold_charm"))
        assertEquals(4, player["zeal", 0])
    }

    @Test
    fun `A pet costs zeal and its creature's trophy`() {
        val player = shopper(zeal = 30)
        player.inventory.add("cockatrice_head_stuffed")

        player.interfaceOption("soul_wars_rewards", "minitrice", "Buy")
        tick()

        assertEquals(1, player.inventory.count("minitrice_2"))
        assertEquals(0, player.inventory.count("cockatrice_head_stuffed"))
        assertEquals(5, player["zeal", 0])
    }

    @Test
    fun `A pet can't be bought without the trophy`() {
        val player = shopper(zeal = 30)

        player.interfaceOption("soul_wars_rewards", "minitrice", "Buy")
        tick()

        assertEquals(30, player["zeal", 0])
        assertTrue(player.inventory.isEmpty())
    }

    @Test
    fun `A gamble costs two zeal`() {
        val player = shopper(zeal = 3)

        player.interfaceOption("soul_wars_rewards", "gamble", "Buy")
        tick()

        assertEquals(1, player["zeal", 0])
        assertEquals(1, player.inventory.count)
    }

    private fun shopper(zeal: Int): Player {
        val player = createPlayer()
        player.open(player.interfaces.gameFrame)
        player["zeal"] = zeal
        player.open("soul_wars_rewards")
        return player
    }
}

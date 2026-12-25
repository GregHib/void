package content.bot.behaviour.condition

import content.entity.combat.target
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.PlayerOnPlayerInteract
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel

class BotTargetConditionsTest {

    private lateinit var player: Player
    private lateinit var target: Player

    @BeforeEach
    fun setup() {
        player = Player()
        target = Player()
        player.combatLevel = 80
        target.combatLevel = 60
    }

    private fun approaching(victim: Player) {
        player.mode = mockk<PlayerOnPlayerInteract>(relaxed = true) { every { this@mockk.target } returns victim }
    }

    private fun fighting(victim: Player) {
        player.mode = mockk<CombatMovement>(relaxed = true) { every { this@mockk.target } returns victim }
        player.target = victim
    }

    private fun parse(type: String, vararg maps: Map<String, Any>) = Condition.parse(listOf(type to maps.toList()), "test").single()

    @Test
    fun `Target checks the child against the player being approached`() {
        approaching(target)
        target.addVarbit("activated_prayers", "protect_from_melee")
        assertTrue(BotTarget(BotPraying(setOf("protect_from_melee"))).check(player))
        assertFalse(BotTarget(BotPraying(setOf("protect_from_magic"))).check(player))
    }

    @Test
    fun `Target checks the child against the player being fought`() {
        fighting(target)
        target.addVarbit("activated_prayers", "protect_from_magic")
        assertTrue(BotTarget(BotPraying(setOf("protect_from_magic"))).check(player))
    }

    @Test
    fun `Target checks the target and not the bot`() {
        approaching(target)
        player.addVarbit("activated_prayers", "protect_from_melee")
        assertFalse(BotTarget(BotPraying(setOf("protect_from_melee"))).check(player))
    }

    @Test
    fun `Target fails without a player target`() {
        target.addVarbit("activated_prayers", "protect_from_melee")
        assertFalse(BotTarget(BotPraying(setOf("protect_from_melee"))).check(player))
    }

    @Test
    fun `Target takes its priority from the child`() {
        assertEquals(BotPraying(setOf("a")).priority, BotTarget(BotPraying(setOf("a"))).priority)
    }

    @Test
    fun `Parse target`() {
        val condition = parse("target", mapOf("praying" to mapOf("id" to "a,b")))
        assertEquals(BotTarget(BotPraying(setOf("a", "b"))), condition)
    }

    @Test
    fun `Parse target without a single child fails`() {
        assertThrows(IllegalStateException::class.java) {
            parse("target", mapOf("praying" to mapOf("id" to "a"), "inventory" to listOf(mapOf("id" to "x"))))
        }
    }

    @Test
    fun `Praying passes with any of the prayers on`() {
        val condition = BotPraying(setOf("protect_from_melee", "protect_from_magic"))
        assertFalse(condition.check(player))
        player.addVarbit("activated_prayers", "protect_from_magic")
        assertTrue(condition.check(player))
    }

    @Test
    fun `Praying fails when other prayers are on`() {
        player.addVarbit("activated_prayers", "smite")
        assertFalse(BotPraying(setOf("protect_from_melee")).check(player))
        assertTrue(BotPraying(setOf("smite")).check(player))
    }

    @Test
    fun `Parse praying`() {
        assertEquals(BotPraying(setOf("smite")), parse("praying", mapOf("id" to "smite")))
        assertEquals(BotPraying(setOf("a", "b")), parse("praying", mapOf("id" to "a,b")))
    }

    @Test
    fun `Target fighting back passes when the target's target is the bot`() {
        fighting(target)
        target.mode = mockk<CombatMovement>(relaxed = true) { every { this@mockk.target } returns player }
        target.target = player
        assertTrue(BotTargetFightingBack.check(player))
    }

    @Test
    fun `Target fighting back fails when the target is idle or fighting someone else`() {
        fighting(target)
        assertFalse(BotTargetFightingBack.check(player))
        val other = Player()
        target.mode = mockk<CombatMovement>(relaxed = true) { every { this@mockk.target } returns other }
        target.target = other
        assertFalse(BotTargetFightingBack.check(player))
    }

    @Test
    fun `Target fighting back fails without a target`() {
        assertFalse(BotTargetFightingBack.check(player))
    }

    @Test
    fun `Parse target fighting back`() {
        assertEquals(BotTargetFightingBack, parse("target_fighting_back", emptyMap()))
    }

    @Test
    fun `Combat difference is the target's level minus the bot's`() {
        approaching(target)
        assertTrue(BotTargetCombatDifference(max = -15).check(player))
        assertTrue(BotTargetCombatDifference(min = -20, max = -20).check(player))
        assertFalse(BotTargetCombatDifference(max = -21).check(player))
        assertFalse(BotTargetCombatDifference(min = 0).check(player))
        target.combatLevel = 100
        assertTrue(BotTargetCombatDifference(min = 20).check(player))
        assertFalse(BotTargetCombatDifference(max = 19).check(player))
    }

    @Test
    fun `Combat difference fails without a target`() {
        assertFalse(BotTargetCombatDifference(max = 100).check(player))
    }

    @Test
    fun `Parse target combat difference`() {
        assertEquals(BotTargetCombatDifference(max = -15), parse("target_combat_difference", mapOf("max" to -15)))
        assertEquals(BotTargetCombatDifference(min = 5, max = 10), parse("target_combat_difference", mapOf("min" to 5, "max" to 10)))
    }

    @Test
    fun `Parse target combat difference without bounds fails`() {
        assertThrows(IllegalStateException::class.java) { parse("target_combat_difference", emptyMap()) }
    }
}

package content.entity.player

import WorldTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.skill.Skill

internal class AdventurersLogsTest : WorldTest() {

    @TestFactory
    fun `Experience milestones are logged`() = listOf(
        Triple(999_999.9, 1_000_000.0, "1000000XP in Strength"),
        Triple(12_999_999.0, 13_000_050.0, "13000000XP in Strength"),
        Triple(14_999_999.0, 15_000_000.0, "15000000XP in Strength"),
        Triple(49_999_999.0, 50_000_000.0, "50000000XP in Strength"),
        Triple(59_999_999.0, 60_000_000.0, "60000000XP in Strength"),
        Triple(99_999.0, 100_000.0, null),
        Triple(13_999_999.0, 14_000_000.0, null),
        Triple(54_999_999.0, 55_000_000.0, null),
    ).map { (from, to, title) ->
        dynamicTest("From $from to $to") {
            val player = createPlayer()
            player.experience.set(Skill.Strength, from)
            player.recentEvents.clear()

            player.experience.set(Skill.Strength, to)

            assertEquals(listOfNotNull(title), player.recentEvents.map { it.title }.filter { "XP in" in it })
        }
    }

    @Test
    fun `Experience milestone describes the experience a player has`() {
        val player = createPlayer()
        player.experience.set(Skill.Strength, 49_999_999.0)

        player.experience.set(Skill.Strength, 50_000_000.0)

        assertEquals("I now have at least 50,000,000 experience points in the Strength skill.", player.recentEvents.last().description)
    }
}

package content.skill.constitution.drink

import WorldTest
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory

internal class MatureAleTest : WorldTest() {

    @TestFactory
    fun `Kegs have the same effect as glasses`() = Tables.get("brewing").rows().flatMap { row ->
        listOf(
            row.item("glass") to row.string("keg"),
            row.item("mature_glass") to row.string("mature_keg"),
        )
    }.map { (glass, keg) ->
        dynamicTest("$keg has the same effect as $glass") {
            val expected = drink(glass)
            assertTrue(expected.inventory.contains("beer_glass"))
            for (pints in 1..4) {
                val player = drink("${keg}_$pints")
                assertTrue(player.inventory.contains(if (pints == 1) "calquat_keg" else "${keg}_${pints - 1}"))
                for (skill in Skill.entries) {
                    assertEquals(expected.levels.get(skill), player.levels.get(skill), skill.name)
                }
            }
        }
    }

    @Test
    fun `Slayer's respite boosts slayer`() {
        assertEquals(51, drink("slayers_respite").levels.get(Skill.Slayer))
        assertEquals(52, drink("slayers_respite_m").levels.get(Skill.Slayer))
    }

    private fun drink(item: String): Player {
        val player = createPlayer(emptyTile)
        for (skill in Skill.entries) {
            player.experience.set(skill, Level.experience(skill, 50))
        }
        player.levels.set(Skill.Constitution, 100)
        player.inventory.add(item)
        player.itemOption("Drink", item)
        return player
    }
}

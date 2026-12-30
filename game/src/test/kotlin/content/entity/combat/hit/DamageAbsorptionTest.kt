package content.entity.combat.hit

import WorldTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.type.Tile

class DamageAbsorptionTest : WorldTest() {

    @Test
    fun `Damage over 200 is partially absorbed`() {
        val (source, target) = combatants(health = 990)

        target.directHit(source, 500, "melee")

        assertEquals(520, target.levels.get(Skill.Constitution))
    }

    @Test
    fun `Melee attack styles use melee absorption`() {
        for (type in listOf("stab", "slash", "crush")) {
            val (source, target) = combatants(health = 990)

            target.directHit(source, 500, type)

            assertEquals(520, target.levels.get(Skill.Constitution), type)
        }
    }

    @Test
    fun `Absorption doesn't prevent a lethal hit`() {
        val (source, target) = combatants(health = 400)

        target.directHit(source, 500, "melee")

        assertEquals(0, target.levels.get(Skill.Constitution))
    }

    @Test
    fun `Absorption doesn't prevent a lethal combat attack`() {
        val (source, target) = combatants(health = 400)

        source.hit(target, weapon = Item.EMPTY, offensiveType = "crush", damage = 500)
        tick()

        assertEquals(0, target.levels.get(Skill.Constitution))
    }

    private fun combatants(health: Int): Pair<Character, Character> {
        val target = createPlayer(Tile(3222, 3218))
        target.levels.set(Skill.Constitution, health)
        target["absorb_melee"] = 10
        val source = createNPC("black_guard_keldagrim_market", Tile(3222, 3219))
        return source to target
    }
}

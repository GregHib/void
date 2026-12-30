package content.minigame.barbarian_assault

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AssaultScoreTest {

    /**
     * https://runescape.wiki/w/Rewards_(Barbarian_Assault)?oldid=5043915#Earning_Honour_points
     */
    @Test
    fun `Rows are worth what they are in the wiki's example`() {
        assertEquals(-10, AssaultScore.worth("runners_escaped", 4))
        assertEquals(4, AssaultScore.worth("rangers_killed", 5))
        assertEquals(4, AssaultScore.worth("fighters_killed", 5))
        assertEquals(3, AssaultScore.worth("healers_killed", 5))
        assertEquals(9, AssaultScore.worth("runners_killed", 5))
        assertEquals(3, AssaultScore.worth("life_points_healed", 600))
        assertEquals(0, AssaultScore.worth("wrong_poison", 2))
        assertEquals(4, AssaultScore.worth("eggs_collected", 20))
        assertEquals(-9, AssaultScore.worth("wrong_attacks", 10))
    }

    @Test
    fun `Penalties and healing stop at their limits`() {
        assertEquals(-10, AssaultScore.worth("wrong_attacks", 11))
        assertEquals(-10, AssaultScore.worth("wrong_attacks", 100))
        assertEquals(-10, AssaultScore.worth("wrong_poison", 40))
        assertEquals(-10, AssaultScore.worth("wrong_poison", 90))
        assertEquals(-9, AssaultScore.worth("runners_escaped", 3))
        assertEquals(28, AssaultScore.worth("life_points_healed", 5120))
        assertEquals(28, AssaultScore.worth("life_points_healed", 9000))
        assertEquals(0, AssaultScore.worth("rangers_killed", 0))
    }
}

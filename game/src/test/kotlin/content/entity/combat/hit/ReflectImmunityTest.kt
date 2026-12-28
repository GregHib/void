package content.entity.combat.hit

import FakeRandom
import WorldTest
import containsMessage
import content.skill.prayer.PrayerConfigs
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ReflectImmunityTest : WorldTest() {

    @ParameterizedTest
    @CsvSource("fumus,0", "umbra,0", "cruor,0", "glacies,0", "nex,75", "black_demon,75")
    fun `Vengeance is used up on creatures who block it`(id: String, reflected: Int) {
        val player = createPlayer()
        player.levels.set(Skill.Constitution, 990)
        player["vengeance"] = true
        val npc = attacker(id)
        val health = npc.levels.get(Skill.Constitution)

        npc.hit(player, offensiveType = "magic", delay = 0, damage = 100)
        tick(2)

        assertFalse(player.contains("vengeance"))
        assertEquals(health - reflected, npc.levels.get(Skill.Constitution))
        assertEquals(reflected == 0, player.containsMessage("You are unable to reflect damage back to this creature."))
    }

    @ParameterizedTest
    @CsvSource("umbra,0", "black_demon,20")
    fun `Deflect curses don't hurt creatures who block them`(id: String, reflected: Int) {
        val player = createPlayer()
        player.levels.set(Skill.Constitution, 990)
        player.levels.set(Skill.Prayer, 99)
        player[PrayerConfigs.PRAYERS] = "curses"
        player.addVarbit(PrayerConfigs.ACTIVE_CURSES, "deflect_magic")
        val npc = attacker(id)
        val health = npc.levels.get(Skill.Constitution)
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.9
        })

        npc.hit(player, offensiveType = "magic", delay = 0, damage = 200)
        tick(2)

        assertEquals(health - reflected, npc.levels.get(Skill.Constitution))
        assertEquals(reflected == 0, player.containsMessage("You are unable to reflect damage back to this creature."))
    }

    private fun attacker(id: String): NPC {
        val npc = createNPC(id)
        // Nex can't be hurt before the fight or her mages until she calls on them
        npc["nex_phase"] = "smoke"
        npc["nex_exposed"] = true
        // Nobody is in her chamber, so she would leave straight away
        npc.softTimers.clear("nex_fight")
        return npc
    }
}

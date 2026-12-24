package content.skill.dungeoneering.boss

import WorldTest
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class UnholyCursebearerTest : WorldTest() {

    private lateinit var player: Player
    private lateinit var boss: NPC

    @BeforeEach
    fun setUp() {
        player = createPlayer(Tile(213, 5130), "cursed")
        player.experience.set(Skill.Attack, 14000000.0)
        player.levels.set(Skill.Attack, 99)
        player.levels.set(Skill.Constitution, 9900)
        boss = createNPC("rand_undead_archmage_1", Tile(216, 5128))
        boss.interactPlayer(player, "Attack")
        tickIf { !player.softTimers.contains("undead_rot") }
    }

    @Test
    fun `Rot gets worse over time`() {
        tick(11)
        assertEquals(98, player.levels.get(Skill.Attack))
        tick(10)
        assertEquals(96, player.levels.get(Skill.Attack))
    }

    @Test
    fun `Fonts restore stats and heal the boss`() {
        tick(11)
        boss.levels.set(Skill.Constitution, 50)
        val font = GameObjects.find(Tile(213, 5131), "unholy_font")

        player.objectOption(font, "Recharge-stats")
        tick(3)

        assertEquals(99, player.levels.get(Skill.Attack))
        assertTrue(boss.levels.get(Skill.Constitution) >= boss.levels.getMax(Skill.Constitution) / 8)
    }

    @Test
    fun `Rot stops outside of the room`() {
        player.tele(3221, 3218)
        tick(12)

        assertFalse(player.softTimers.contains("undead_rot"))
    }
}

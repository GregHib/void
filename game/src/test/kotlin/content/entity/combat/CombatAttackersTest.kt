package content.entity.combat

import WorldTest
import content.entity.player.effect.skulled
import npcOption
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.Character
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.combatLevel
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CombatAttackersTest : WorldTest() {

    private val tile = Tile(3222, 3218)

    @Test
    fun `All attackers stop when a player despawns`() {
        val player = createPlayer(tile)
        player["god_mode"] = true
        val attackers = attack(player)

        Despawn.player(player)

        assertEquals(listOf(EmptyMode, EmptyMode, EmptyMode), attackers.map { it.mode })
    }

    @Test
    fun `All attackers stop when a kalphite queen transforms`() {
        val queen = createNPC("kalphite_queen", tile)
        val attackers = attack(queen)

        queen.levels.set(Skill.Constitution, 0)

        assertEquals(listOf(EmptyMode, EmptyMode, EmptyMode), attackers.map { it.mode })
    }

    @Test
    fun `Every attacker of a player in multi-combat is skulled and can be fought back`() {
        val victim = createFighter(tile, "victim")
        val first = createFighter(tile.addX(1), "first")
        val second = createFighter(tile.addX(-1), "second")

        first.playerOption(victim, "Attack")
        tick(3)
        second.playerOption(victim, "Attack")
        tick(3)

        assertEquals(listOf<Character>(first, second), victim.attackers)
        assertTrue(first.skulled)
        assertTrue(second.skulled)

        victim.playerOption(second, "Attack")
        tick(3)

        assertTrue(victim in second.attackers)
        assertFalse(victim.skulled)
    }

    @Test
    fun `Attackers aren't listed twice when a fight lapses`() {
        val player = createPlayer(tile)
        val npc = createNPC("rat", tile.addX(1))
        npc["god_mode"] = true
        npc["in_multi_combat"] = true
        player["in_multi_combat"] = true

        player.npcOption(npc, "Attack")
        tick(3)
        npc.stop("under_attack")
        tick(6)
        assertEquals(listOf<Character>(player), npc.attackers)

        player.mode = EmptyMode
        assertTrue(npc.attackers.isEmpty())
    }

    @Test
    fun `Each tzhaar mej only calls nearby helpers`() {
        val player = createPlayer(tile)
        player["god_mode"] = true
        player["in_multi_combat"] = true
        val mejs = listOf(createNPC("tzhaar_mej", tile.addX(1)), createNPC("tzhaar_mej", tile.addX(-1)))
        val near = createNPC("tzhaar_ket", tile.addY(-3))
        val far = createNPC("tzhaar_ket", tile.addY(-12))

        for (mej in mejs) {
            mej["in_multi_combat"] = true
            mej.mode = CombatMovement(mej, player)
        }
        near["in_multi_combat"] = true
        tick(8)

        assertTrue(player.attackers.containsAll(mejs))
        assertEquals(player, near.target)
        assertNull(far.target)
    }

    private fun createFighter(tile: Tile, name: String): Player {
        val player = createPlayer(tile, name)
        player["in_wilderness"] = true
        player["in_multi_combat"] = true
        player["god_mode"] = true
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.experience.set(skill, 1_000_000.0)
        }
        player.combatLevel = 80
        player.options.set(1, "Attack")
        return player
    }

    private fun attack(target: Character): List<NPC> {
        target["in_multi_combat"] = true
        val attackers = listOf(
            createNPC("rat", target.tile.addX(-1)),
            createNPC("rat", target.tile.addY(-1)),
            createNPC("rat", target.tile.addX(target.size)),
        )
        for (attacker in attackers) {
            attacker["in_multi_combat"] = true
            attacker.mode = CombatMovement(attacker, target)
        }
        tick(4)
        assertEquals(attackers.toSet<Character>(), target.attackers.toSet())
        return attackers
    }
}

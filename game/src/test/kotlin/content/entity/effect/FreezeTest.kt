package content.entity.effect

import WorldTest
import content.entity.combat.hit.hit
import content.entity.effect.toxin.curePoison
import content.entity.effect.toxin.poison
import content.entity.effect.toxin.poisoned
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import playerOption
import world.gregs.voidps.engine.client.instruction.handle.interactObject
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.remaining
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.type.Tile

class FreezeTest : WorldTest() {

    @Test
    fun `Frozen players can't move or interact`() {
        val player = createPlayer(Tile(3229, 3215))

        player.freeze(10)
        tick(1)

        player.walkTo(Tile(3228, 3215))
        tick(4)
        assertEquals(Tile(3229, 3215), player.tile)

        val ladder = GameObjects.find(Tile(3229, 3213), "lumbridge_tower_ladder_south")
        player.interactObject(ladder, "Climb-up")
        tick(4)
        assertEquals(Tile(3229, 3215), player.tile)
    }

    @Test
    fun `Frozen players have to attack again once their target is out of reach`() {
        val player = createPlayer(Tile(3104, 3600))
        val target = createPlayer(Tile(3105, 3600), "target")
        for (fighter in listOf(player, target)) {
            // High enough to be attacked in the wilderness
            for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
                fighter.experience.set(skill, Level.experience(skill, 60))
            }
            fighter.levels.set(Skill.Constitution, 990)
        }
        player.playerOption(target, "Attack")
        tick(2)
        assertTrue(player.mode is CombatMovement)
        player.freeze(40)
        tick(6)
        assertTrue(player.mode is CombatMovement)
        for (tile in listOf(player.tile, player.tile.addX(3))) {
            target.tele(tile)
            tick(2)
            assertEquals(EmptyMode, player.mode)
            player.playerOption(target, "Attack")
            tick(2)
            assertEquals(EmptyMode, player.mode)
            target.tele(player.tile.addX(1))
            tick(2)
            assertEquals(EmptyMode, player.mode)
            player.playerOption(target, "Attack")
            tick(2)
            assertTrue(player.mode is CombatMovement)
        }
    }

    @Test
    fun `Ice spells freeze durations`() {
        val expected = mapOf("ice_rush" to 8, "ice_burst" to 17, "ice_blitz" to 25, "ice_barrage" to 33)
        for ((spell, ticks) in expected) {
            assertEquals(ticks, Tables.int("spells.$spell.freeze_ticks"), spell)
        }
    }

    @Test
    fun `Ice barrage freezes an unfrozen target`() {
        val player = createPlayer(Tile(3229, 3215))
        val target = createPlayer(Tile(3229, 3216)) { it.levels.set(Skill.Constitution, 990) }

        player.hit(target, offensiveType = "magic", spell = "ice_barrage", damage = 100)
        tick(1)

        assertTrue(target.frozen)
        assertFalse(held(player))
    }

    @Test
    fun `Recast while frozen does not refresh and after immunity freezes again`() {
        val player = createPlayer(Tile(3229, 3215))
        val target = createPlayer(Tile(3229, 3216)) { it.levels.set(Skill.Constitution, 990) }
        val barrage = { player.hit(target, offensiveType = "magic", spell = "ice_barrage", damage = 100) }

        barrage()
        tick(1)
        assertTrue(target.frozen)
        assertFalse(held(player))

        tick(10)
        barrage()
        tick(1)
        assertTrue(held(player))
        assertTrue(target.remaining("frozen") in 20..25)
        tick(24)
        assertFalse(target.frozen)
        assertTrue(target.frozenImmune)
        barrage()
        tick(1)
        assertFalse(target.frozen)

        tick(10)
        assertFalse(target.frozenImmune)
        barrage()
        tick(1)
        assertTrue(target.frozen)
    }

    private fun held(player: Player) = player["messages", emptyList<String>()].any { it.contains("already held") }

    @Test
    fun `Dying clears the freeze`() {
        val player = createPlayer(Tile(3229, 3215))
        val attacker = createPlayer(Tile(3229, 3216))

        player.freeze(30)
        tick(1)
        assertTrue(player.frozen)

        attacker.hit(player, offensiveType = "melee", damage = player.levels.get(Skill.Constitution))
        tick(10)

        assertFalse(player.frozen)
        assertFalse(player.frozenImmune)
        assertTrue(attacker.freeze(player, 10))
    }

    @Test
    fun `Poison doesn't thaw a frozen npc nor a freeze cure it`() {
        val player = createPlayer(Tile(3229, 3215))
        val npc = createNPC("guard_falador", Tile(3229, 3216))

        player.poison(npc, 20)
        npc.freeze(10)
        tick(1)
        assertTrue(npc.poisoned)

        npc.curePoison()
        player.poison(npc, 20)
        tick(1)
        assertTrue(npc.frozen)
        npc.walkTo(Tile(3229, 3218))
        tick(3)
        assertEquals(Tile(3229, 3216), npc.tile)
    }

    @Test
    fun `Freezing an npc again keeps it frozen`() {
        val npc = createNPC("rat", Tile(3229, 3215))

        npc.freeze(10)
        tick(1)
        npc.freeze(10)
        tick(1)

        assertTrue(npc.frozen)
        assertTrue(npc.hasClock("movement_delay"))
    }

    @Test
    fun `A freeze holds its target for every tick of its duration and no longer`() {
        val caster = createPlayer(emptyTile.addX(-1))
        val npc = createNPC("guard_falador", emptyTile)
        tick(2)

        caster.hit(npc, offensiveType = "magic", spell = "ice_rush", damage = 10)
        repeat(8) {
            npc.walkTo(emptyTile.addY(25))
            tick(1)
            assertEquals(emptyTile, npc.tile)
        }
        npc.walkTo(emptyTile.addY(25))
        tick(1)

        assertNotEquals(emptyTile, npc.tile)
    }
}

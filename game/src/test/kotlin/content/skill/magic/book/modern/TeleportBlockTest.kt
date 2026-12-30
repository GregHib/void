package content.skill.magic.book.modern

import WorldTest
import content.skill.magic.book.modern.teleBlock
import content.skill.magic.book.modern.teleBlockCounter
import content.skill.magic.book.modern.teleBlocked
import content.skill.prayer.getActivePrayerVarKey
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.type.Tile

class TeleportBlockTest : WorldTest() {

    @Test
    fun `Tele Block lasts five minutes`() {
        val caster = createPlayer(Tile(3100, 3600), "caster")
        val target = createPlayer(Tile(3101, 3600), "target")
        caster.teleBlock(target, 500)
        tick(495)
        assertTrue(target.teleBlocked)
        tick(10)
        assertFalse(target.teleBlocked)
    }

    @Test
    fun `Protect from Magic halves Tele Block`() {
        val caster = createPlayer(Tile(3100, 3600), "caster")
        val target = createPlayer(Tile(3101, 3600), "target")
        target.addVarbit(target.getActivePrayerVarKey(), "protect_from_magic")
        caster.teleBlock(target, 500)
        tick(245)
        assertTrue(target.teleBlocked)
        tick(10)
        assertFalse(target.teleBlocked)
    }

    @Test
    fun `Immune players can't be teleblocked`() {
        val caster = createPlayer(Tile(3100, 3600), "caster")
        val target = createPlayer(Tile(3101, 3600), "target")
        target.teleBlockCounter = -1
        caster.teleBlock(target, 500)
        assertFalse(target.teleBlocked)
    }

    @Test
    fun `Dying ends Tele Block`() {
        val caster = createPlayer(Tile(3100, 3600), "caster")
        val target = createPlayer(Tile(3101, 3600), "target")
        caster.teleBlock(target, 500)
        target.levels.set(Skill.Constitution, 0)
        tick(8)
        assertFalse(target.dead)
        assertFalse(target.teleBlocked)
    }

    @Test
    fun `Tele Block carries on after logging back in`() {
        val caster = createPlayer(Tile(3100, 3600), "caster")
        val target = createPlayer(Tile(3101, 3600), "target")
        caster.teleBlock(target, 500)
        tick(200)
        Despawn.player(target)
        assertTrue(target.teleBlocked)
        Spawn.player(target)
        tick(295)
        assertTrue(target.teleBlocked)
        tick(10)
        assertFalse(target.teleBlocked)
    }

    @Test
    fun `Tele Block saved with a longer count wears off in time`() {
        val target = createPlayer(Tile(3101, 3600), "target")
        target.teleBlockCounter = 460
        Spawn.player(target)
        tick(495)
        assertTrue(target.teleBlocked)
        tick(10)
        assertFalse(target.teleBlocked)
    }
}

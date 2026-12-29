package content.skill.magic.book.modern

import WorldTest
import content.skill.magic.book.modern.teleBlock
import content.skill.magic.book.modern.teleBlockCounter
import content.skill.magic.book.modern.teleBlocked
import content.skill.prayer.getActivePrayerVarKey
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
}

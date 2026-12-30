package content.skill.magic.jewellery

import WorldTest
import content.area.wilderness.wildernessLevel
import content.entity.combat.hit.damage
import content.entity.combat.hit.directHit
import content.skill.magic.book.modern.teleBlockCounter
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class RingOfLifeTest : WorldTest() {

    @Test
    fun `Not triggered when hit doesn't reduce hp under 10 percent`() {
        val player = createPlayer()
        player.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        player.setLevel(Skill.Constitution, 500)

        player.damage(100)
        tick()

        assertEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(400, player.levels.get(Skill.Constitution))
    }

    @Test
    fun `Triggered when hit reduced hp to exactly 10 percent`() {
        val player = createPlayer(Tile(3000, 3400))
        player.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        player.setLevel(Skill.Constitution, 250)
        player.directHit(200)

        player.damage(25)
        tick(6)

        assertNotEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(25, player.levels.get(Skill.Constitution))
        assertEquals(Tile(3221, 3219), player.tile)
    }

    @Test
    fun `Hit remaining hp over 10 percent kills player`() {
        val player = createPlayer(Tile(3000, 3400))
        player.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        player.setLevel(Skill.Constitution, 250)
        player.directHit(200)

        player.damage(100)
        tick(7)

        assertNotEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(250, player.levels.get(Skill.Constitution))
        assertEquals(Tile(3221, 3219), player.tile)
    }

    @TestFactory
    fun `Saves player up to level 30 wilderness`() = listOf(
        20 to Tile(3100, 3672),
        21 to Tile(3100, 3680),
        29 to Tile(3100, 3744),
        30 to Tile(3100, 3752),
    ).map { (level, tile) ->
        dynamicTest("Level $level") {
            val player = createWearer(tile)
            assertEquals(level, player.wildernessLevel)

            player.damage(25)
            tick(6)

            assertNotEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
            assertEquals(Tile(3221, 3219), player.tile)
        }
    }

    @Test
    fun `Not triggered or used up at level 31 wilderness`() {
        val tile = Tile(3100, 3760)
        val player = createWearer(tile)
        assertEquals(31, player.wildernessLevel)

        player.damage(25)
        tick(6)

        assertEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(tile, player.tile)
    }

    @Test
    fun `Not used up when teleport is blocked after triggering`() {
        val player = createWearer(Tile(3000, 3400))

        player.damage(25)
        tick()
        player.teleBlockCounter = 100
        tick(6)

        assertEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(Tile(3000, 3400), player.tile)
    }

    @Test
    fun `Not used up until teleport can start`() {
        val player = createWearer(Tile(3000, 3400))

        player.damage(25)
        player.damage(5, delay = 3)
        tick(2)
        assertEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)

        tick(8)
        assertNotEquals("ring_of_life", player.equipped(EquipSlot.Ring).id)
        assertEquals(Tile(3221, 3219), player.tile)
    }

    private fun createWearer(tile: Tile): Player {
        val player = createPlayer(tile)
        player.equipment.set(EquipSlot.Ring.index, "ring_of_life")
        player.setLevel(Skill.Constitution, 250)
        player.directHit(200)
        return player
    }

    private fun Player.setLevel(skill: Skill, level: Int) {
        levels.set(skill, level)
        experience.set(skill, Level.experience(skill, level))
    }
}

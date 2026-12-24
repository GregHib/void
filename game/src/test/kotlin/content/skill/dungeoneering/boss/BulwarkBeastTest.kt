package content.skill.dungeoneering.boss

import WorldTest
import content.entity.combat.hit.hit
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile

class BulwarkBeastTest : WorldTest() {

    private val spawn = Tile(197, 5142)

    @Test
    fun `Armour blocks everything but magic`() {
        val player = createPlayer(Tile(196, 5140))
        val beast = createNPC("rand_boulder_beast_7_armoured", spawn)

        assertEquals(0, player.hit(beast, offensiveType = "slash", damage = 50))
        assertEquals(0, player.hit(beast, offensiveType = "range", damage = 50))
        assertEquals(50, player.hit(beast, offensiveType = "magic", damage = 50, delay = 0))
    }

    @Test
    fun `Pickaxe breaks through armour`() {
        val player = createPlayer(Tile(196, 5140))
        player.inventory.add("novite_pickaxe")
        val beast = createNPC("rand_boulder_beast_7_armoured", spawn)

        repeat(40) {
            player.hit(beast, offensiveType = "slash", damage = 50)
        }
        tickIf { !beast.transformed }

        assertEquals("rand_boulder_beast_7_broken", beast.transformId)
        assertEquals(beast.levels.getMax(Skill.Constitution), beast.levels.get(Skill.Constitution))
        assertEquals(50, player.hit(beast, offensiveType = "slash", damage = 50))
    }

    @Test
    fun `Armour can't be damaged without a pickaxe`() {
        val player = createPlayer(Tile(196, 5140))
        val beast = createNPC("rand_boulder_beast_7_armoured", spawn)

        repeat(40) {
            player.hit(beast, offensiveType = "slash", damage = 50)
        }
        tick(2)

        assertFalse(beast.transformed)
    }

    @Test
    fun `Take pickaxe from the rock`() {
        val player = createPlayer(Tile(194, 5150))
        val rock = GameObjects.find(Tile(193, 5150), "bulwark_beast_pickaxe_rock")

        player.objectOption(rock, "Take-pickaxe")
        tick(2)

        assertTrue(player.inventory.contains("novite_pickaxe"))
    }
}

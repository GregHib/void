package content.skill.cooking

import WorldTest
import containsMessage
import dialogueOption
import interfaceOption
import itemOnItem
import itemOnObject
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SwampPasteTest : WorldTest() {

    @Test
    fun `Mix swamp tar with flour`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("swamp_tar", 5)
        player.inventory.add("pot_of_flour")

        player.itemOnItem("pot_of_flour", "swamp_tar")
        tick(3)

        assertEquals(4, player.inventory.count("swamp_tar"))
        assertEquals(0, player.inventory.count("pot_of_flour"))
        assertEquals(1, player.inventory.count("raw_swamp_paste"))
        assertEquals(1, player.inventory.count("empty_pot"))
    }

    @Test
    fun `Paste is cooked one at a time`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_swamp_paste", 50)
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick()
        player.interfaceOption("skill_creation_amount", "increment", "+1")
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(12)

        val cooked = player.inventory.count("swamp_paste")
        assertTrue(cooked in 1..49)
        assertEquals(50 - cooked, player.inventory.count("raw_swamp_paste"))
        assertEquals(cooked * 2.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Paste can't be cooked on a range`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_swamp_paste")
        val range = createObject("cooking_range_lumbridge_castle", emptyTile.addY(1))

        player.itemOnObject(range, 0)
        tick(8)

        assertTrue(player.containsMessage("Nothing interesting happens."))
        assertEquals(1, player.inventory.count("raw_swamp_paste"))
        assertEquals(0.0, player.experience.get(Skill.Cooking))
    }

    @Test
    fun `Other food still cooks on the same range`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_shrimps")
        val range = createObject("cooking_range_lumbridge_castle", emptyTile.addY(1))

        player.itemOnObject(range, 0)
        tick(8)

        assertEquals(0, player.inventory.count("raw_shrimps"))
    }

    @Test
    fun `A stack of paste needs a free slot to cook`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("raw_swamp_paste", 2)
        player.inventory.add("bronze_dagger", 27)
        val fire = createObject("fire_orange", emptyTile.addY(1))

        player.itemOnObject(fire, 0)
        tick()
        player.dialogueOption(id = "dialogue_skill_creation", component = "choice1")
        tick(8)

        assertEquals(2, player.inventory.count("raw_swamp_paste"))
        assertEquals(0.0, player.experience.get(Skill.Cooking))
        assertTrue(player.containsMessage("inventory"))
    }
}

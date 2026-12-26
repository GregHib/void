package content.skill.crafting

import WorldTest
import continueDialogue
import itemOnItem
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals

class CraftingTest : WorldTest() {

    @Test
    fun `Craft with thread and needle`() {
        val player = createPlayer(Tile(3082, 3430))
        player.inventory.add("needle")
        player.inventory.add("thread")
        player.inventory.add("leather")

        player.itemOnItem(0, 2)
        tick(1)
        player.continueDialogue("dialogue_skill_creation", "choice1")
        tick(3)

        assertEquals(1, player.inventory.count("needle"))
        assertEquals(1, player.inventory.count("thread"))
        assertEquals(0, player.inventory.count("leather"))
        assertEquals(1, player.inventory.count("leather_gloves"))
        assertNotEquals(0.0, player.experience.get(Skill.Crafting))
    }

    @Test
    fun `Use thread when crafting multiple`() {
        val player = createPlayer(Tile(3082, 3430))
        player.levels.set(Skill.Crafting, 99)
        player.inventory.add("needle")
        player.inventory.add("thread")
        player.inventory.add("red_dragon_leather")
        player["thread_used"] = 4

        player.itemOnItem(0, 2)
        tick(1)
        player.continueDialogue("dialogue_skill_creation", "choice1")
        tick(3)

        assertEquals(1, player.inventory.count("needle"))
        assertEquals(0, player.inventory.count("thread"))
        assertEquals(0, player.inventory.count("red_dragon_leather"))
        assertEquals(1, player.inventory.count("red_dragonhide_vambraces"))
        assertNotEquals(0.0, player.experience.get(Skill.Crafting))
    }

    @Test
    fun `Craft with a sacred clay needle`() {
        val player = createPlayer(Tile(3082, 3430))
        player.inventory.set(0, "sacred_clay_needle", 24450)
        // Clay tools give their bonus from level 40
        player.experience.set(Skill.Crafting, 37_224.0)
        player.inventory.add("thread")
        player.inventory.add("leather")

        player.itemOnItem(0, 2)
        tick(1)
        player.continueDialogue("dialogue_skill_creation", "choice1")
        tick(3)

        assertEquals("sacred_clay_needle", player.inventory[0].id)
        assertEquals(1, player.inventory.count("leather_gloves"))
        assertEquals(37_224.0 + 27.6, player.experience.get(Skill.Crafting))
    }

    @Test
    fun `Mix primary dyes into secondary colours`() {
        val mixes = mapOf(
            "orange_dye" to ("red_dye" to "yellow_dye"),
            "green_dye" to ("blue_dye" to "yellow_dye"),
            "purple_dye" to ("blue_dye" to "red_dye"),
        )
        for ((result, dyes) in mixes) {
            val player = createPlayer(Tile(3082, 3430))
            player.inventory.add(dyes.first)
            player.inventory.add(dyes.second)

            player.itemOnItem(0, 1)
            tick(3)

            assertEquals(1, player.inventory.count(result), result)
            assertEquals(0, player.inventory.count(dyes.first), result)
            assertEquals(0, player.inventory.count(dyes.second), result)
        }
    }
}

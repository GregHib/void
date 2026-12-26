package content.area.kandarin.baxtorian_falls.ancient_cavern

import WorldTest
import containsMessage
import itemOnObject
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DragonForgeTest : WorldTest() {

    private val everything = listOf("ruined_dragon_armour_lump", "ruined_dragon_armour_slice", "ruined_dragon_armour_shard", "blast_fusion_hammer")

    @TestFactory
    fun `Forge a dragon platebody`() = everything.map { used ->
        dynamicTest("using $used") {
            val player = smith(everything)
            val experience = player.experience.get(Skill.Smithing)

            player.use(used)

            assertEquals(1, player.inventory.count("dragon_platebody"))
            assertEquals(27, player.inventory.spaces)
            assertEquals(experience + 2000.0, player.experience.get(Skill.Smithing))
        }
    }

    @TestFactory
    fun `Every item is needed`() = everything.map { missing ->
        dynamicTest("without $missing") {
            val items = everything - missing
            val player = smith(items)

            player.use(items.first())

            assertEquals(0, player.inventory.count("dragon_platebody"))
            assertTrue(items.all { player.inventory.contains(it) })
        }
    }

    @Test
    fun `Ninety two smithing is needed`() {
        val player = smith(everything, level = 91)

        player.use("ruined_dragon_armour_lump")

        assertEquals(0, player.inventory.count("dragon_platebody"))
        assertTrue(everything.all { player.inventory.contains(it) })
    }

    @Test
    fun `Bars can't be smithed on the forge's anvils`() {
        val player = smith(listOf("rune_bar", "hammer"))

        player.use("rune_bar")

        assertTrue(player.containsMessage("The anvil resists the metal pushing it away."))
        assertNull(player.menu)
    }

    @Test
    fun `The anvils of the forge are in the cavern above Kuradal`() {
        assertNotNull(GameObjects.findOrNull(Tile(1747, 5286, 1), "dragon_forge_anvil"))
    }

    private fun smith(items: List<String>, level: Int = 92): Player {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, level)
        for (item in items) {
            player.inventory.add(item)
        }
        return player
    }

    private fun Player.use(item: String) {
        val anvil = createObject("dragon_forge_anvil", emptyTile.addY(1))
        itemOnObject(anvil, inventory.indexOf(item))
        tick(7)
        if (dialogue != null) {
            skipDialogues()
        }
    }
}

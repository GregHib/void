package content.minigame.barrows

import FakeRandom
import WorldTest
import containsMessage
import dialogueContinue
import dialogueOption
import itemOption
import objectOption
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNull
import world.gregs.voidps.engine.client.variable.MapValues
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Region
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BarrowsTest : WorldTest() {

    @Test
    fun `Complete barrows run`() {
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int): Int = bitCount
        })
        val player = createPlayer(Tile(3574, 3298))
        player["auto_retaliate"] = true
        player["god_mode"] = true
        player["insta_kill"] = true
        player.inventory.add("spade")

        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val dharok = GameObjects.find(Tile(3554, 9714, 3), "dharok_sarcophagus")
        player.objectOption(dharok, "Search")
        tick(9)
        assertTrue(player["dharok_killed", false])

        player.tele(3557, 3297)
        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val verac = GameObjects.find(Tile(3573, 9705, 3), "verac_sarcophagus")
        player.objectOption(verac, "Search")
        tick(9)
        assertTrue(player["verac_killed", false])

        player.tele(3565, 3289)
        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val ahrim = GameObjects.find(Tile(3555, 9698, 3), "ahrim_sarcophagus")
        player.objectOption(ahrim, "Search")
        tick(9)
        assertTrue(player["ahrim_killed", false])

        player.tele(3566, 3276)
        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val karil = GameObjects.find(Tile(3550, 9682, 3), "karil_sarcophagus")
        player.objectOption(karil, "Search")
        tick(9)
        assertTrue(player["karil_killed", false])

        player.tele(3577, 3283)
        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val guthan = GameObjects.find(Tile(3538, 9703, 3), "guthan_sarcophagus")
        player.objectOption(guthan, "Search")
        tick(9)
        assertTrue(player["guthan_killed", false])

        player.tele(3553, 3283)
        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val torag = GameObjects.find(Tile(3569, 9685, 3), "torag_sarcophagus")
        player.objectOption(torag, "Search")
        tick(3)
        player.dialogueContinue()
        player.dialogueOption("line1")
        tick(2)
        assertEquals(0, player.tile.level)

        player.tele(3552, 9694)
        val chest = GameObjects.find(Tile(3551, 9695), "barrows_chest")
        player.objectOption(chest, "Open")
        tick(1)
        player.objectOption(chest, "Search")
        tick(10)
        assertTrue(player["torag_killed", false])
        player.objectOption(chest, "Search")
        tick(2)
        assertTrue(player.containsMessage("The cave begins to collapse"))
    }

    @Test
    fun `Chest rolls once plus once for every brother killed`() {
        val player = createLooter("ahrim", "dharok", "guthan", "karil", "torag", "verac")
        val maximums = mutableListOf<Int>()
        setRandom(object : FakeRandom() {
            override fun nextInt(from: Int, until: Int): Int {
                maximums.add(until)
                return until - 1
            }
        })

        player.searchChest()

        // 1/102 chance of getting any of the 24 pieces
        assertEquals(7, maximums.count { it == 102 * 24 })
        assertEquals(7, player.inventory.count("dragon_med_helm"))
    }

    @Test
    fun `Chest only gives different pieces from the brothers killed`() {
        val player = createLooter("verac")

        player.searchChest()

        assertEquals(1, player.inventory.count("veracs_helm"))
        assertEquals(1, player.inventory.count("veracs_brassard"))
        assertEquals(2, player.inventory.count)
    }

    @Test
    fun `Leaving area removes brother`() {
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int): Int = bitCount
        })
        val player = createPlayer(Tile(3574, 3298))
        player["god_mode"] = true
        player.inventory.add("spade")

        player.itemOption("Dig", "spade")
        tick(2)
        assertEquals(3, player.tile.level)
        val dharok = GameObjects.find(Tile(3554, 9714, 3), "dharok_sarcophagus")
        player.objectOption(dharok, "Search")
        tick(8)
        assertTrue(player.contains("dharok_spawn"))
        val stairs = GameObjects.find(Tile(3557, 9718, 3), "dharok_stairs")
        player.objectOption(stairs, "Climb-up")
        tick(5)
        assertFalse(player.contains("dharok_spawn"))
        assertNull(NPCs.findOrNull(Region(14231).toLevel(3), "dharok_the_wretched"))
    }

    @Test
    fun `Every brother has a head for the crypts and tunnels`() {
        val heads = (VariableDefinitions.get("barrows_brother_head")!!.values as MapValues).values

        for (brother in Tables.get("barrows_brothers").rows()) {
            assertTrue(heads.containsKey(brother.rowId), "${brother.rowId} has no crypt head")
            assertTrue(heads.containsKey("${brother.rowId}_tunnels"), "${brother.rowId} has no tunnel head")
        }
    }

    private fun createLooter(vararg brothers: String): Player {
        val player = createPlayer(Tile(3565, 3298))
        player.tele(3552, 9694)
        for (brother in brothers) {
            player["${brother}_killed"] = true
        }
        player["barrows_kills"] = brothers.size
        player["barrows_kill_levels"] = 1012
        player["barrows_chest_open"] = true
        tick()
        return player
    }

    private fun Player.searchChest() {
        val chest = GameObjects.find(Tile(3551, 9695), "barrows_chest")
        objectOption(chest, "Search")
        tick(2)
    }
}

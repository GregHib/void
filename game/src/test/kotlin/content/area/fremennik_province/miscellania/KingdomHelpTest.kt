package content.area.fremennik_province.miscellania

import FakeRandom
import WorldTest
import containsMessage
import content.quest.miniquest.barbarian_training.BarbarianTraining
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class KingdomHelpTest : WorldTest() {

    // Always succeed without finding any gems
    private fun oreOnly() = object : FakeRandom() {
        override fun nextInt(until: Int): Int = if (until == 256) 2 else super.nextInt(until)
    }

    private fun regent(tile: Tile, vararg items: String): Player {
        val player = createPlayer(tile)
        player["throne_of_miscellania"] = "completed"
        player["royal_trouble"] = "completed"
        for (skill in listOf(Skill.Mining, Skill.Woodcutting, Skill.Fishing, Skill.Herblore, Skill.Farming)) {
            player.levels.set(skill, 99)
        }
        for (item in items) {
            player.inventory.add(item)
        }
        player.inventory.add("shark", player.inventory.spaces)
        return player
    }

    private fun Player.mineCoal() = objectOption(GameObjects.find(Tile(2526, 3892), "coal_rocks_dungeon_2"), "Mine")

    @Test
    fun `Coal is given to Magnus without needing space`() {
        setRandom(oreOnly())
        val player = regent(Tile(2525, 3892), "bronze_pickaxe")

        player.mineCoal()
        tickIf { player["kingdom_approval", 32] == 32 }

        assertEquals(33, player["kingdom_approval", 0])
        assertEquals(0, player.inventory.count("coal"))
        assertTrue(player.containsMessage("You manage to mine some coal, and give it to Miner Magnus."))
        assertEquals(0.1, player.experience.get(Skill.Mining))
    }

    @Test
    fun `Gems are worth more`() {
        val player = regent(Tile(2525, 3892), "bronze_pickaxe")

        player.mineCoal()
        tickIf { player["kingdom_approval", 32] == 32 }

        assertEquals(0, (player["kingdom_approval", 0] - 32) % 6)
        assertEquals(0, player.inventory.count("uncut_sapphire"))
    }

    @Test
    fun `Maple logs are given to Leif`() {
        val player = regent(Tile(2541, 3872), "bronze_hatchet")
        val tree = GameObjects.find(Tile(2542, 3872), "maple_tree_three")

        player.objectOption(tree, "Chop down")
        tickIf { player["kingdom_approval", 32] == 32 }

        assertEquals(33, player["kingdom_approval", 0])
        assertEquals(0, player.inventory.count("maple_logs"))
    }

    @Test
    fun `Hardwood is given to Kjallak after Royal Trouble`() {
        for ((tile, id) in listOf(Tile(2595, 3893) to "teak_3", Tile(2598, 3894) to "mahogany_tree_2")) {
            val player = createPlayer(tile.addY(-1), id)
            player["throne_of_miscellania"] = "completed"
            player.levels.set(Skill.Woodcutting, 99)
            player.inventory.add("bronze_hatchet")
            val tree = GameObjects.find(tile, id)

            player.objectOption(tree, "Chop down")
            tick(8)
            assertEquals(32, player["kingdom_approval", 32], id)
            assertNotNull(player.dialogue, id)

            player["royal_trouble"] = "completed"
            player.objectOption(tree, "Chop down")
            tickIf { player["kingdom_approval", 32] == 32 }
            assertEquals(35, player["kingdom_approval", 0], id)
        }
    }

    @Test
    fun `Fish are given to Frodi`() {
        for ((option, tool) in listOf("Cage" to "lobster_pot", "Harpoon" to "harpoon")) {
            val player = createPlayer(Tile(2577, 3850), tool)
            player["throne_of_miscellania"] = "completed"
            player.levels.set(Skill.Fishing, 99)
            player.inventory.add(tool)
            player.inventory.add("shark", 27)
            val spot = createNPC("fishing_spot_miscellania", Tile(2576, 3850))

            player.npcOption(spot, option)
            tickIf { player["kingdom_approval", 32] == 32 }

            assertEquals(33, player["kingdom_approval", 0], option)
            assertTrue(player.containsMessage("give it to Fisherman Frodi"), option)
        }
    }

    @Test
    fun `Fishing barehanded for Frodi doesn't train strength`() {
        val player = createPlayer(Tile(2577, 3850))
        player["throne_of_miscellania"] = "completed"
        player["barbarian_training_barehand"] = BarbarianTraining.STARTED
        player.levels.set(Skill.Fishing, 99)
        player.levels.set(Skill.Strength, 99)
        val spot = createNPC("fishing_spot_miscellania", Tile(2576, 3850))

        player.npcOption(spot, "Harpoon")
        tickIf { player["kingdom_approval", 32] == 32 }

        assertEquals(0.1, player.experience.get(Skill.Fishing))
        assertEquals(0.1, player.experience.get(Skill.Strength))
    }

    @Test
    fun `Gems from a star on Miscellania are kept`() {
        // Regents and strangers, neither owes the King anything for a star
        for (regent in listOf(true, false)) {
            val player = createPlayer(Tile(2531, 3886), "star_$regent")
            if (regent) {
                player["throne_of_miscellania"] = "completed"
            }
            player.levels.set(Skill.Mining, 99)
            player.inventory.add("bronze_pickaxe")
            val star = createObject("crashed_star_tier_1", Tile(2531, 3887))

            player.objectOption(star, "Mine")
            tickIf { !player.inventory.contains("uncut_sapphire") }

            assertEquals(32, player["kingdom_approval", 32])
            assertFalse(player.containsMessage("Miner Magnus"))
        }
    }

    @Test
    fun `Subjects stop a regent who's done enough`() {
        setRandom(oreOnly())
        val player = regent(Tile(2525, 3892), "bronze_pickaxe")
        player["kingdom_approval"] = 127

        player.mineCoal()
        tick(20)

        assertNotNull(player.dialogue)
        assertEquals(0.0, player.experience.get(Skill.Mining))
    }

    @Test
    fun `The King's coal can't be mined without his approval`() {
        setRandom(oreOnly())
        val player = createPlayer(Tile(2525, 3892))
        player.levels.set(Skill.Mining, 99)
        player.inventory.add("bronze_pickaxe")

        player.mineCoal()
        tick(20)

        assertNotNull(player.dialogue)
        assertEquals(0.0, player.experience.get(Skill.Mining))
        assertEquals(0, player.inventory.count("coal"))
    }

    @Test
    fun `Resources elsewhere are kept`() {
        setRandom(oreOnly())
        val player = createPlayer(emptyTile)
        player["throne_of_miscellania"] = "completed"
        player.levels.set(Skill.Mining, 99)
        player.inventory.add("bronze_pickaxe")
        val rocks = createObject("coal_rocks_dungeon_2", emptyTile.addY(1))

        player.objectOption(rocks, "Mine")
        tickIf { !player.inventory.contains("coal") }

        assertEquals(32, player["kingdom_approval", 32])
        assertEquals(50.0, player.experience.get(Skill.Mining))
        assertFalse(player.containsMessage("Miner Magnus"))
    }
}

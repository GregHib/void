package content.minigame.herblore_habitat

import FakeRandom
import WorldTest
import dialogueOption
import intEntry
import interfaceOption
import npcOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PapaMamboTest : WorldTest() {

    private fun visitor(): Pair<Player, NPC> {
        val player = createPlayer(Tile(2951, 2934))
        player.updateJadinkoWeek()
        return player to createNPC("papa_mambo_kharazi_jungle", Tile(2952, 2934))
    }

    private fun Player.option(npc: NPC, option: String) {
        npcOption(npc, option)
        tick(3)
    }

    private fun Player.catchAll(god: Boolean) {
        for (row in Tables.get("jadinkos").rows().filter { god || !it.bool("god") }) {
            addVarbit("jadinkos_caught", row.rowId)
        }
    }

    @TestFactory
    fun `Weekly reward`() = listOf(Skill.Farming, Skill.Hunter, Skill.Herblore).mapIndexed { index, skill ->
        dynamicTest("Improve $skill") {
            setRandom(object : FakeRandom() {
                override fun nextInt(until: Int) = 0
            })
            val (player, mambo) = visitor()
            player.experience.set(skill, 1986068.0) // 80
            player.levels.set(skill, 80)
            player.catchAll(god = false)
            val before = player.experience.get(skill)

            player.option(mambo, "Talk-to")
            player.skipDialogues()
            player.dialogueOption(index + 1)
            tick()
            player.skipDialogues()
            tick()

            assertEquals(2 * 80 * 80 - 4 * 80 + 200.0, player.experience.get(skill) - before)
            assertEquals(1, player.inventory.count("witchdoctor_robes") + player.inventory.count("witchdoctor_legs"))
            assertFalse(player.hasClock("witchdoctor_boost"))

            // Only once a week
            player.option(mambo, "Talk-to")
            player.skipDialogues()
            assertEquals(2 * 80 * 80 - 4 * 80 + 200.0, player.experience.get(skill) - before)
        }
    }

    @Test
    fun `God jadinko reward`() {
        val (player, mambo) = visitor()
        player.experience.set(Skill.Hunter, 1986068.0)
        player.catchAll(god = true)
        player["jadinko_reward_claimed"] = true
        val before = player.experience.get(Skill.Hunter)

        player.option(mambo, "Talk-to")
        player.skipDialogues()
        player.dialogueOption(2)
        tick()
        player.skipDialogues()
        tick()

        assertEquals((2 * 80 * 80 - 4 * 80 + 200) / 2.0, player.experience.get(Skill.Hunter) - before)
        assertEquals(1, player.inventory.count("witchdoctor_mask"))
        assertTrue(player.hasClock("witchdoctor_boost"))
    }

    @Test
    fun `Clothes are kept until there is space`() {
        val (player, mambo) = visitor()
        player.inventory.add("spade", 28)
        player.catchAll(god = false)
        player.option(mambo, "Talk-to")
        player.skipDialogues()
        player.dialogueOption(1)
        tick()
        player.skipDialogues()
        tick()
        val experience = player.experience.get(Skill.Farming)
        assertTrue(player["jadinko_gift_owed", false])

        player.inventory.remove("spade")
        player.option(mambo, "Talk-to")
        player.skipDialogues()
        tick()

        assertFalse(player["jadinko_gift_owed", false])
        assertEquals(27, player.inventory.count("spade"))
        assertTrue(player.inventory.isFull())
        assertEquals(experience, player.experience.get(Skill.Farming))
    }

    @Test
    fun `Pay to build a feature`() {
        val (player, mambo) = visitor()
        player.inventory.add("coins", 100_000)

        player.option(mambo, "Build")
        player.skipDialogues()
        player.dialogueOption(2)
        tick()
        player.skipDialogues()
        player.dialogueOption(1)
        tick()

        assertEquals("pond", player["habitat_feature", "none"])
        assertEquals(35_000, player.inventory.count("coins"))
    }

    @Test
    fun `Free seeds are only given once`() {
        val (player, mambo) = visitor()
        player["habitat_talked_to_mambo"] = true
        player.option(mambo, "Talk-to")
        player.skipDialogues()
        player.dialogueOption(5)
        tick()
        player.skipDialogues()
        tick()

        for (colour in listOf("red", "green", "blue")) {
            assertEquals(1, player.inventory.count("${colour}_blossom_seed"))
        }
        assertTrue(player["habitat_free_seeds", false])
    }

    @Test
    fun `Ward off a jadinko with striped vines`() {
        val (player, mambo) = visitor()
        player.inventory.add("striped_vine", 3)
        player["farming_vine_flower_patch_herblore_habitat"] = "red_blossom_1"
        assertTrue(player.containsVarbit("jadinkos_attracted", "common"))

        player.option(mambo, "Ward-off")
        assertEquals("jadinko_ward", player.menu)
        player.interfaceOption("jadinko_ward", "igneous", "Ward")
        tick()
        assertFalse(player.contains("jadinko_ward"))
        player.option(mambo, "Ward-off")
        player.interfaceOption("jadinko_ward", "common", "Ward")
        tick()
        player.intEntry(2)
        tick()

        assertEquals("common", player["jadinko_ward", ""])
        assertEquals(1, player.inventory.count("striped_vine"))
        assertFalse(player.containsVarbit("jadinkos_attracted", "common"))
        player.skipDialogues()
        tick(30 * 100 - 50)
        assertEquals("common", player["jadinko_ward", ""])
        tick(100)
        assertFalse(player.contains("jadinko_ward"))
        assertTrue(player.containsVarbit("jadinkos_attracted", "common"))
    }
}

package content.quest.free.gunnars_ground

import WorldTest
import content.entity.player.bank.bank
import dialogueContinue
import dialogueOption
import itemOption
import kotlinx.coroutines.runBlocking
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.data.SaveQueue
import world.gregs.voidps.engine.data.Storage
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class GunnarsGroundPostQuestTest : WorldTest() {
    override var loadNpcs: Boolean = true

    private val pieces = listOf(
        Triple("dororan_ruby_bracelet", 42, 2000.0),
        Triple("dororan_dragonstone_necklace", 72, 10000.0),
        Triple("dororan_onyx_amulet", 90, 20000.0),
    )

    @Test
    fun `Engraving every piece of jewellery gives experience once`() {
        val player = createCompleted(crafting = 90)
        player.levels.set(Skill.Crafting, 90)
        val start = player.experience.get(Skill.Crafting)
        var total = 0.0
        for ((variable, _, experience) in pieces) {
            player.openEngraving()
            player.dialogueOption(1)
            player.skipDialogues()
            assertNull(player.dialogue)
            total += experience
            assertEquals(1, player[variable, 0])
            assertEquals(start + total, player.experience.get(Skill.Crafting))
        }
        assertEquals(32000.0, total)
        assertEquals(0, player.inventory.count)

        player.talkTo(dororan())
        player.skipDialogues()
        assertEquals("dialogue_multi5", player.dialogue) // Nothing left to engrave
        assertEquals(start + 32000.0, player.experience.get(Skill.Crafting))
    }

    @TestFactory
    fun `Engraving needs the Crafting level`() = pieces.mapIndexed { index, (variable, level, _) ->
        dynamicTest(variable) {
            val player = createCompleted(crafting = level - 1)
            for (i in 0 until index) {
                player[pieces[i].first] = 1
            }
            val start = player.experience.get(Skill.Crafting)
            player.openEngraving()
            player.dialogueOption(1)
            assertEquals("dialogue_obj_box", player.dialogue)
            player.skipDialogues()
            assertEquals(0, player[variable, 0])
            assertEquals(start, player.experience.get(Skill.Crafting))

            // Temporary boosts work
            player.levels.boost(Skill.Crafting, 1)
            player.openEngraving()
            player.dialogueOption(1)
            player.skipDialogues()
            assertEquals(1, player[variable, 0])
        }
    }

    @Test
    fun `Declined engraving is asked about again until it is done`() {
        val player = createCompleted(crafting = 42)
        player.openEngraving()
        player.dialogueOption(2)
        player.skipDialogues()
        assertTrue(player["dororan_engraving_declined", false])
        assertEquals(0, player["dororan_ruby_bracelet", 0])

        player.openEngraving()
        player.dialogueOption(1)
        player.skipDialogues()
        assertFalse(player["dororan_engraving_declined", false])
        assertEquals(1, player["dororan_ruby_bracelet", 0])
    }

    @Test
    fun `Post quest progress is saved`() {
        val player = createCompleted(crafting = 42)
        player.openEngraving()
        player.dialogueOption(1)
        player.skipDialogues()
        player.openOther()
        player.dialogueOption(4)
        player.skipDialogues()

        runBlocking { get<SaveQueue>().direct().join() }
        val loaded = get<Storage>().load(player.accountName)!!.variables
        assertEquals(1, loaded["dororan_ruby_bracelet"])
        assertEquals(1, loaded["dororan_boots_replaced"])

        val relogged = createPlayer(Tile(3160, 3434), "relogged") {
            for ((key, value) in loaded.filterKeys { it.startsWith("dororan") || it.startsWith("gudrun") || it == "gunnars_ground" }) {
                it[key] = value
            }
        }
        relogged.talkTo(dororan())
        relogged.skipDialogues()
        relogged.dialogueOption(1)
        relogged.skipDialogues()
        relogged.dialogueOption(1)
        relogged.skipDialogues()
        assertEquals(0, relogged["dororan_dragonstone_necklace", 0]) // Moved on to the second piece
        assertTrue(relogged["dororan_engraving_declined", false])
    }

    @Test
    fun `Lost boots are replaced`() {
        val player = createCompleted()
        player.openOther()
        assertEquals("dialogue_multi5", player.dialogue)
        player.dialogueOption(4)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("swanky_boots"))
        assertEquals(1, player["dororan_boots_replaced", 0])

        player.openOther()
        assertEquals("dialogue_multi4", player.dialogue)
    }

    @TestFactory
    fun `Boots aren't replaced when owned`() = listOf<Pair<String, (Player) -> Unit>>(
        "worn" to { it.equipment.set(EquipSlot.Feet.index, "swanky_boots") },
        "banked" to { it.bank.add("swanky_boots") },
        "in the costume room" to { it.addVarbit("poh_costume_room_ame_inv", "swanky_boots_poh") },
    ).map { (name, give) ->
        dynamicTest(name) {
            val player = createCompleted()
            give(player)
            player.openOther()
            assertEquals("dialogue_multi4", player.dialogue)
        }
    }

    @Test
    fun `Boots cost a ruby ring once the free pairs run out`() {
        val player = createCompleted()
        player["dororan_boots_replaced"] = 10
        player.openOther()
        player.dialogueOption(4)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("swanky_boots"))
        player.inventory.clear()

        player.openOther()
        player.dialogueOption(4)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertTrue(player.inventory.isEmpty())

        player.inventory.add("ruby_ring")
        player.openOther()
        player.dialogueOption(4)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals(0, player.inventory.count("ruby_ring"))
        assertEquals(1, player.inventory.count("swanky_boots"))
        assertEquals(11, player["dororan_boots_replaced", 0])
    }

    @Test
    fun `Copy of the poem can be read`() {
        val player = createCompleted()
        player.openOther()
        player.dialogueOption(3)
        player.skipDialogues()
        assertEquals(1, player.inventory.count("gunnars_ground_post_quest"))

        player.itemOption("Read", "gunnars_ground_post_quest")
        tick()
        assertTrue(player.hasOpen("letter_scroll"))
    }

    @Test
    fun `Nothing is given with a full inventory`() {
        val player = createCompleted()
        player.inventory.add("bronze_dagger", 28)
        player.openOther()
        player.dialogueOption(3)
        player.dialogueContinue()
        assertTrue(player.dialogue!!.startsWith("dialogue_message"))
        player.skipDialogues()

        player.openOther()
        player.dialogueOption(4)
        player.skipDialogues()
        assertEquals(28, player.inventory.count("bronze_dagger"))
        assertEquals(0, player["dororan_boots_replaced", 0])
    }

    @Test
    fun `Gudrun can be asked about the house and her presents`() {
        val player = createCompleted()
        player.openGudrun()
        assertEquals("dialogue_multi3", player.dialogue)
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        assertNull(player.dialogue)

        for ((variable) in pieces) {
            player[variable] = 1
            player.openGudrun()
            assertEquals("dialogue_multi4", player.dialogue)
            player.dialogueOption(3)
            player.skipDialogues()
            assertNull(player.dialogue)
        }
    }

    private fun dororan() = NPCs.first { it.id == "dororan_after_quest" }

    private fun gudrun() = NPCs.first { it.id == "gudrun_after_quest" }

    private fun Player.talkTo(npc: NPC) {
        assertNull(dialogue)
        tick(4) // Finish any engraving animation
        npcOption(npc, "Talk-to")
        tickIf(20) { dialogue == null }
    }

    /**
     * Up to the choice of whether to engrave the next piece of jewellery
     */
    private fun Player.openEngraving() {
        talkTo(dororan())
        skipDialogues()
        dialogueOption(1)
        skipDialogues()
        if (this["dororan_ruby_bracelet", 0] == 0 && !this["dororan_engraving_declined", false]) {
            dialogueOption(1)
            skipDialogues()
        }
        assertEquals("dialogue_multi2", dialogue)
    }

    private fun Player.openOther() {
        talkTo(dororan())
        skipDialogues()
        if (this["dororan_onyx_amulet", 0] == 0) {
            dialogueOption(2)
            skipDialogues()
        }
    }

    private fun Player.openGudrun() {
        talkTo(gudrun())
        skipDialogues()
        assertEquals("dialogue_multi2", dialogue)
        dialogueOption(1)
        skipDialogues()
    }

    private fun createCompleted(crafting: Int = 1): Player {
        val player = createPlayer(Tile(3160, 3434))
        player["gunnars_ground"] = "completed"
        player["dororan"] = "hidden"
        player["gudrun"] = "hidden"
        player["dororan_after_quest"] = "shown"
        player["gudrun_after_quest"] = "shown"
        player.experience.set(Skill.Crafting, Level.experience(Skill.Crafting, crafting))
        return player
    }
}

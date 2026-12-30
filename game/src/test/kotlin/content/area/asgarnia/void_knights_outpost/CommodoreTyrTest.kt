package content.area.asgarnia.void_knights_outpost

import WorldTest
import content.entity.player.bank.bank
import content.entity.player.equip.Equipment
import dialogueOption
import npcOption
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import skipDialogues
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.SettingsReload
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import java.util.Properties

class CommodoreTyrTest : WorldTest() {

    @BeforeEach
    fun setup() {
        skipMissing(true)
    }

    @AfterEach
    fun reset() {
        skipMissing(false)
    }

    @Test
    fun `Buy back Korasi's sword`() {
        val player = veteran()
        player.inventory.add("coins", 300_000)

        player.ask(SWORD)
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("korasis_sword"))
        assertEquals(50_000, player.inventory.count("coins"))
    }

    @Test
    fun `The sword isn't returned to a player who still has it`() {
        val player = veteran()
        player.inventory.add("coins", 300_000)
        player.bank.add("korasis_sword")

        player.ask(SWORD)

        assertNull(player.dialogue)
        assertEquals(0, player.inventory.count("korasis_sword"))
        assertEquals(300_000, player.inventory.count("coins"))
    }

    @Test
    fun `The sword needs 250,000 coins`() {
        val player = veteran()
        player.inventory.add("coins", 249_999)

        player.ask(SWORD)
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("korasis_sword"))
        assertEquals(249_999, player.inventory.count("coins"))
    }

    @Test
    fun `The quest's levels stand in for the quest`() {
        val player = createPlayer(Tile(2683, 2670))
        player.inventory.add("coins", 300_000)
        player.inventory.add("void_knight_top")
        player["commendations"] = 200

        player.ask(SWORD)
        assertNull(player.dialogue)
        assertEquals(0, player.inventory.count("korasis_sword"))

        player.ask(UPGRADE)
        assertNull(player.dialogue)
        assertEquals(1, player.inventory.count("void_knight_top"))
        assertEquals(200, player["commendations", 0])
    }

    @Test
    fun `Trade both pieces for elite armour of a chosen order`() {
        val player = veteran()
        player.inventory.add("void_knight_top")
        player.inventory.add("void_knight_robe")
        player["commendations"] = 250

        player.ask(UPGRADE)
        player.dialogueOption(3)
        player.skipDialogues()
        // The order is only asked for once
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals("justiciar", player["void_knight_order", "none"])
        assertEquals(1, player.inventory.count("elite_void_knight_top_justiciar"))
        assertEquals(1, player.inventory.count("elite_void_knight_robe_justiciar"))
        assertEquals(0, player.inventory.count("void_knight_top"))
        assertEquals(50, player["commendations", 0])
        assertNull(player.dialogue)
    }

    @Test
    fun `Both with too few Commendations only upgrades the top`() {
        val player = veteran()
        player["void_knight_order"] = "executioner"
        player.inventory.add("void_knight_top")
        player.inventory.add("void_knight_robe")
        player["commendations"] = 150

        player.ask(UPGRADE)
        player.dialogueOption(3)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("elite_void_knight_top_executioner"))
        assertEquals(1, player.inventory.count("void_knight_robe"))
        assertEquals(50, player["commendations", 0])
    }

    @Test
    fun `An upgrade needs the regular piece`() {
        val player = veteran()
        player["void_knight_order"] = "guardian"
        player.inventory.add("void_knight_top")
        player["commendations"] = 250

        player.ask(UPGRADE)
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("void_knight_top"))
        assertEquals(250, player["commendations", 0])
    }

    @Test
    fun `Recolour elite armour wherever it is kept`() {
        val player = veteran()
        player["void_knight_order"] = "guardian"
        player.inventory.add("coins", 100_000)
        player.inventory.add("elite_void_knight_top_guardian")
        player.bank.add("elite_void_knight_robe_guardian")
        player.equipment.set(EquipSlot.Legs.index, "elite_void_knight_robe_guardian")
        player.equipment.set(EquipSlot.Chest.index, "elite_void_knight_top_guardian")
        player.equipment.set(EquipSlot.Hands.index, "void_knight_gloves")
        player.equipment.set(EquipSlot.Hat.index, "void_melee_helm")
        tick()
        assertTrue(Equipment.hasEliteVoidEffect(player))

        player.ask(RECOLOUR)
        player.dialogueOption(3)
        player.skipDialogues()

        assertEquals("executioner", player["void_knight_order", "none"])
        assertEquals(0, player.inventory.count("coins"))
        assertEquals(1, player.inventory.count("elite_void_knight_top_executioner"))
        assertEquals(1, player.bank.count("elite_void_knight_robe_executioner"))
        assertEquals(1, player.equipment.count("elite_void_knight_top_executioner"))
        assertEquals(1, player.equipment.count("elite_void_knight_robe_executioner"))
        assertTrue(Equipment.hasEliteVoidEffect(player))
    }

    @Test
    fun `Recolouring needs 100,000 coins`() {
        val player = veteran()
        player["void_knight_order"] = "guardian"
        player.inventory.add("coins", 99_999)
        player.inventory.add("elite_void_knight_top_guardian")

        player.ask(RECOLOUR)
        player.dialogueOption(2)
        player.skipDialogues()

        assertEquals("guardian", player["void_knight_order", "none"])
        assertEquals(1, player.inventory.count("elite_void_knight_top_guardian"))
        assertEquals(99_999, player.inventory.count("coins"))
    }

    @Test
    fun `Tyr offers nothing before the quests when they aren't skipped`() {
        skipMissing(false)
        val player = veteran()
        val tyr = createNPC("commodore_tyr_pest_control", Tile(2683, 2671))

        player.npcOption(tyr, "Talk-to")
        tick(2)

        assertFalse(player.dialogue?.startsWith("dialogue_multi") == true)
        assertNull(player.dialogue)
    }

    private fun skipMissing(skip: Boolean) {
        val properties = Properties()
        properties.putAll(settings)
        properties["quests.requirements.skipMissing"] = skip.toString()
        Settings.load(properties)
        SettingsReload.now()
    }

    /**
     * A player with the levels The Void Stares Back asks for
     */
    private fun veteran(): Player {
        val player = createPlayer(Tile(2683, 2670))
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Magic, Skill.Construction, Skill.Crafting, Skill.Smithing, Skill.Firemaking, Skill.Summoning)) {
            player.experience.set(skill, Level.experience(skill, 80))
        }
        return player
    }

    /**
     * Talks to Tyr, picks [option] from his menu and reads on to the next choice or the end
     */
    private fun Player.ask(option: Int) {
        val tyr = createNPC("commodore_tyr_pest_control", Tile(2683, 2671))
        npcOption(tyr, "Talk-to")
        tick(2)
        skipDialogues()
        dialogueOption(option)
        skipDialogues()
    }

    companion object {
        private const val SWORD = 3
        private const val UPGRADE = 4
        private const val RECOLOUR = 5
    }
}

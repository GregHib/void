package content.area.misthalin.wizards_tower

import WorldTest
import containsMessage
import content.minigame.great_orb_project.GreatOrbProject
import dialogueContinue
import dialogueOption
import intEntry
import interfaceOption
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import playerOption
import skipDialogues
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

internal class RunecraftingGuildTest : WorldTest() {

    private lateinit var vief: NPC
    private lateinit var acantha: NPC

    @BeforeEach
    fun setup() {
        createNPC("wizard_elriss", Tile(1692, 5465, 2))
        vief = createNPC("wizard_vief", Tile(1700, 5466, 2))
        acantha = createNPC("wizard_acantha", Tile(1697, 5471, 2))
        tick()
    }

    @Test
    fun `Vief explains the rules before letting a player join`() {
        val player = createPlayer(Tile(1700, 5467, 2), "joiner")
        player.npcOption(vief, "Join")
        tick(2)
        player.skipDialogues()
        assertTrue(player["gop_rules_explained", false])
        assertEquals("", player["gop_team", ""])
        // Yellow good, green bad. Got it.
        player.dialogueOption(2)
        player.skipDialogues()
        tick()
        player.npcOption(vief, "Join")
        tick(2)
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals("yellow", player["gop_team", ""])
        assertEquals("yellow_attractor", player.equipped(EquipSlot.Weapon).id)
    }

    @Test
    fun `Acantha adds a player to her team when offered help`() {
        val player = createPlayer(Tile(1697, 5470, 2), "helper")
        player.npcOption(acantha, "Talk-to")
        tick(2)
        player.dialogueContinue()
        player.dialogueOption(1)
        player.skipDialogues()
        assertEquals("green", player["gop_team", ""])
        assertTrue(player["gop_rules_explained", false])
    }

    @Test
    fun `Can't join a team with more members than the other`() {
        val first = createPlayer(Tile(1700, 5467, 2), "first")
        val second = createPlayer(Tile(1700, 5467, 2), "second")
        assertTrue(GreatOrbProject.join(first, "yellow"))
        assertFalse(GreatOrbProject.join(second, "yellow"))
        assertEquals("green", GreatOrbProject.lobby.smallestTeam())
        assertTrue(GreatOrbProject.join(second, "green"))
    }

    @Test
    fun `Wizards assign players to the smallest team`() {
        val wizard = createNPC("wizard_runecrafting_guild_3", Tile(1692, 5475, 2))
        val first = createPlayer(Tile(1700, 5467, 2), "first")
        val second = createPlayer(Tile(1692, 5474, 2), "second")
        GreatOrbProject.join(first, "yellow")
        second["gop_rules_explained"] = true
        second.npcOption(wizard, "Join-game")
        tick(4)
        assertEquals("green", second["gop_team", ""])
    }

    @Test
    fun `Can't join while carrying too much`() {
        val player = createPlayer(Tile(1700, 5467, 2), "burdened")
        player.inventory.add("coal", 27)
        assertTrue(GreatOrbProject.cantJoin(player))
        assertFalse(GreatOrbProject.join(player, "yellow"))
        assertEquals("", player["gop_team", ""])
        assertEquals(27, player.inventory.count("coal"))
        assertFalse(player.inventory.contains("yellow_repeller"))
    }

    @Test
    fun `Team members can't be traded`() {
        val player = createPlayer(Tile(1700, 5467, 2), "busy")
        val other = createPlayer(Tile(1700, 5468, 2), "trader")
        GreatOrbProject.join(player, "yellow")
        other.playerOption(player, "Trade with")
        tick(2)
        assertTrue(other.containsMessage("busy is busy with the Great Orb Project at the moment."))
    }

    @Test
    fun `Buy rewards with tokens`() {
        val player = shopper(300)
        player.interfaceOption("rc_guild_rewards", "chaos_talisman", "Buy 1")
        player.interfaceOption("rc_guild_rewards", "confirm", "Confirm")
        assertEquals(1, player.inventory.count("chaos_talisman"))
        assertEquals(175, player.inventory.count("runecrafting_guild_token"))
        player.interfaceOption("rc_guild_rewards", "rune_essence", "Buy X")
        player.intEntry(60)
        assertTrue(player.containsMessage("You may only buy a maximum of 50 items at a time."))
        player.interfaceOption("rc_guild_rewards", "confirm", "Confirm")
        assertEquals(50, player.inventory.count("pure_essence_noted"))
        assertEquals(125, player.inventory.count("runecrafting_guild_token"))
    }

    @Test
    fun `Can't buy rewards without enough tokens`() {
        val player = shopper(49)
        player.interfaceOption("rc_guild_rewards", "air_talisman", "Buy 1")
        player.interfaceOption("rc_guild_rewards", "confirm", "Confirm")
        assertTrue(player.containsMessage("You do not have enough tokens to buy that item."))
        assertFalse(player.inventory.contains("air_talisman"))
        assertEquals(49, player.inventory.count("runecrafting_guild_token"))
    }

    @Test
    fun `Entering the guild requires Rune Mysteries`() {
        val player = createPlayer(Tile(3106, 3160, 1), "novice")
        player.experience.set(Skill.Runecrafting, 101_333.0)
        val portal = GameObjects.find(Tile(3107, 3160, 1), "portal_runecrafting_guild")
        player.objectOption(portal, "Enter")
        tick(10)
        assertEquals(1, player.tile.level)
        player.dialogueContinue()
        player["rune_mysteries"] = "completed"
        player.objectOption(portal, "Enter")
        tick(10)
        assertEquals(2, player.tile.level)
    }

    @Test
    fun `Any wizard in the guild can remove a player from their team`() {
        val wizard = createNPC("wizard_runecrafting_guild_3", Tile(1692, 5475, 2))
        val player = createPlayer(Tile(1692, 5474, 2), "quitter")
        GreatOrbProject.join(player, "yellow")
        player.npcOption(wizard, "Talk-to")
        tick(2)
        player.dialogueContinue()
        player.dialogueOption(1)
        tick()
        assertEquals("", player["gop_team", ""])
        assertFalse(player.inventory.contains("yellow_repeller"))
    }

    @Test
    fun `The map shows where every altar talisman leads`() {
        val talismans = Tables.get("rc_guild_rewards").rows().map { it.item("item") }.filter { it.endsWith("_talisman") }
        for (talisman in talismans + "omni_talisman") {
            assertNotNull(Tables.stringOrNull("rc_guild_map.${talisman.removeSuffix("_talisman")}.text"), talisman)
        }
    }

    @Test
    fun `Ava's attractor can be removed`() {
        val player = createPlayer(Tile(3222, 3222), "ranger")
        player.equipment.set(EquipSlot.Cape.index, "avas_attractor")
        player.itemOption("Remove", "avas_attractor", id = "worn_equipment", component = "cape_slot", inventory = "worn_equipment", slot = EquipSlot.Cape.index)
        tick()
        assertTrue(player.equipped(EquipSlot.Cape).isEmpty())
    }

    @Test
    fun `Wands only stop other weapons being wielded`() {
        val player = createPlayer(Tile(1700, 5467, 2), "dresser")
        GreatOrbProject.join(player, "yellow")
        player.inventory.add("gold_ring")
        player.inventory.add("bronze_dagger")
        player.itemOption("Wear", "gold_ring")
        player.itemOption("Wield", "bronze_dagger")
        tick()
        assertEquals("gold_ring", player.equipped(EquipSlot.Ring).id)
        assertEquals("yellow_attractor", player.equipped(EquipSlot.Weapon).id)
    }

    @TestFactory
    fun `Reward costs match the prices shown`() = Tables.get("rc_guild_rewards").rows().map { row ->
        DynamicTest.dynamicTest(row.rowId) {
            val id = ItemDefinitions.get(row.item("item")).id
            assertEquals(EnumDefinitions.definitions[1680].map!![id], row.int("cost"))
        }
    }

    private fun shopper(tokens: Int): Player {
        val player = createPlayer(Tile(1692, 5466, 2), "shopper")
        player.inventory.add("runecrafting_guild_token", tokens)
        player.open("rc_guild_rewards")
        return player
    }
}

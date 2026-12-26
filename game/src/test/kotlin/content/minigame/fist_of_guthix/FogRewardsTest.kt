package content.minigame.fist_of_guthix

import FakeRandom
import WorldTest
import containsMessage
import content.entity.death.NPCDeath
import content.skill.magic.spell.hasSpellItems
import content.skill.magic.spell.removeSpellItems
import content.skill.runecrafting.Runecrafting
import dialogueOption
import interfaceOption
import itemOnNpc
import itemOption
import npcOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skipDialogues
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

internal class FogRewardsTest : WorldTest() {

    private val lobby = Tile(1697, 5600)

    private fun Player.buy(item: String, option: String = "Buy 1") {
        open("fist_of_guthix_rewards")
        interfaceOption("fist_of_guthix_rewards", item, option)
        tick()
    }

    @Test
    fun `Everything in the shop exists and wears out`() {
        for (row in Tables.get("fist_of_guthix_rewards").rows()) {
            assertTrue(ItemDefinitions.contains(row.rowId), row.rowId)
            assertTrue(row.int("cost") > 0)
            assertEquals(row.intOrNull("recharge") == null, row.itemOrNull("worn_out") == null)
        }
        assertEquals(35, Tables.get("fist_of_guthix_rewards").rows().size)
    }

    @Test
    fun `Buy rewards with tokens`() {
        val player = createPlayer(lobby)
        player.inventory.add("fist_of_guthix_token", 1000)

        player.buy("rune_spikeshield_100", "Buy 5")

        assertEquals(5, player.inventory.count("rune_spikeshield_100"))
        assertEquals(0, player.inventory.count("fist_of_guthix_token"))
        player.buy("rune_spikeshield_100")
        assertEquals(5, player.inventory.count("rune_spikeshield_100"))
    }

    @Test
    fun `Only one pair of skilling gloves can be owned`() {
        val player = createPlayer(lobby)
        player.inventory.add("fist_of_guthix_token", 1000)

        player.buy("irit_gloves")
        player.buy("irit_gloves")

        assertEquals(1, player.inventory.count("irit_gloves"))
        assertEquals(925, player.inventory.count("fist_of_guthix_token"))
        assertEquals(100, player.inventory.charges(player, player.inventory.indexOf("irit_gloves")))
        player.itemOption("Inspect", "irit_gloves")
        tick()
        assertTrue(player.containsMessage("100 charges"))
    }

    @ParameterizedTest
    @CsvSource("battle_hood_0,battle_hood_100,25", "worn_out_dragon,dragon_gauntlets,50", "rune_berserker_shield_0,rune_berserker_shield_100,30")
    fun `Reggie recharges worn out items`(id: String, charged: String, cost: Int) {
        val wornOut = if (id == "worn_out_dragon") "dragon_gauntlets_worn_out" else id
        val player = createPlayer(lobby)
        val reggie = createNPC("reggie", lobby.addY(1))
        player.inventory.add(wornOut)
        player.inventory.add("fist_of_guthix_token", cost)

        player.itemOnNpc(reggie, 0)
        tick(4)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()

        assertEquals(charged, player.inventory[0].id)
        assertEquals(0, player.inventory.count("fist_of_guthix_token"))
    }

    @Test
    fun `Recharging needs enough tokens`() {
        val player = createPlayer(lobby)
        val reggie = createNPC("reggie", lobby.addY(1))
        player.inventory.add("battle_hood_0")
        player.inventory.add("fist_of_guthix_token", 24)

        player.itemOnNpc(reggie, 0)
        tick(4)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()

        assertEquals("battle_hood_0", player.inventory[0].id)
        assertEquals(24, player.inventory.count("fist_of_guthix_token"))
    }

    @ParameterizedTest
    @CsvSource("combat_hood_60,combat_hood_0", "bronze_gauntlets,worn_out_bronze_gauntlets")
    fun `Reggie uncharges items for free`(charged: String, wornOut: String) {
        val player = createPlayer(lobby)
        val reggie = createNPC("reggie", lobby.addY(1))
        player.inventory.add(charged)

        player.itemOnNpc(reggie, 0)
        tick(4)
        player.skipDialogues()
        player.dialogueOption("line1")
        tick()

        assertEquals(wornOut, player.inventory[0].id)
    }

    @Test
    fun `Gauntlets only wear out when lost on death`() {
        val player = createPlayer(Tile(3221, 3218))
        player.inventory.add("rune_gauntlets")
        player.equipment.set(EquipSlot.Hands.index, "dragon_gauntlets")

        FogWares.wearOutGauntlets(player)

        assertEquals("worn_out_rune_gauntlets", player.inventory[0].id)
        assertEquals("dragon_gauntlets_worn_out", player.equipped(EquipSlot.Hands).id)
    }

    @Test
    fun `Runecrafting gloves double experience until they crumble`() {
        val player = createPlayer()
        player.experience.set(Skill.Runecrafting, 14000000.0)
        player.equipment.transaction { set(EquipSlot.Hands.index, Item("air_runecrafting_gloves", 10)) }
        player.inventory.add("rune_essence", 20)
        val before = player.experience.get(Skill.Runecrafting)

        scripts.filterIsInstance<Runecrafting>().first().bindRunes(player, "air_rune")

        // Twenty essence at five experience, ten of them doubled
        assertEquals(150.0, player.experience.get(Skill.Runecrafting) - before, 0.01)
        assertTrue(player.equipped(EquipSlot.Hands).isEmpty())
        assertTrue(player.containsMessage("The charges in your gloves have been used up and they crumble to dust."))
    }

    @Test
    fun `Fishing gloves give more experience for their fish`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int): Int = 0
        })
        val player = createPlayer(emptyTile)
        player.experience.set(Skill.Fishing, 14000000.0)
        player.equipment.transaction { set(EquipSlot.Hands.index, Item("swordfish_gloves", 1000)) }
        player.inventory.add("harpoon")
        val before = player.experience.get(Skill.Fishing)
        val spot = createNPC("fishing_spot_cage_harpoon_catherby", emptyTile.addY(1))

        player.npcOption(spot, "Harpoon")
        tickIf { !player.inventory.contains("raw_swordfish") }

        val caught = player.inventory.count("raw_swordfish")
        assertEquals(caught * 200.0, player.experience.get(Skill.Fishing) - before, 0.01)
        assertEquals(1000 - caught, player.equipment.charges(player, EquipSlot.Hands.index))
    }

    @Test
    fun `Herb gloves swap half of herbs`() {
        val player = createPlayer()
        val npc = createNPC("man_varrock")
        player.equipment.transaction { set(EquipSlot.Hands.index, Item("kwuarm_gloves", 100)) }
        setRandom(object : FakeRandom() {
            override fun nextBoolean() = true
        })
        assertEquals("grimy_kwuarm", FogWares.replaceHerb(player, npc, Item("grimy_guam")).id)
        assertEquals(99, player.equipment.charges(player, EquipSlot.Hands.index))
        assertEquals("bones", FogWares.replaceHerb(player, npc, Item("bones")).id)
        setRandom(object : FakeRandom() {
            override fun nextBoolean() = false
        })
        assertEquals("grimy_guam", FogWares.replaceHerb(player, npc, Item("grimy_guam")).id)
        assertEquals(99, player.equipment.charges(player, EquipSlot.Hands.index))
        assertEquals("grimy_kwuarm", FogWares.replaceHerb(player, npc, Item("grimy_kwuarm")).id)
        assertEquals(98, player.equipment.charges(player, EquipSlot.Hands.index))
    }

    @Test
    fun `Dragon slayer gloves give more slayer experience on a dragon task`() {
        val player = createPlayer()
        val dragon = createNPC("blue_dragon")
        player.equipment.transaction { set(EquipSlot.Hands.index, Item("dragon_slayer_gloves", 1000)) }
        player["slayer_target"] = "blue_dragons"
        player["slayer_task_remaining"] = 50
        val death = scripts.filterIsInstance<NPCDeath>().first()
        death.slay(player, dragon)
        val with = player.experience.get(Skill.Slayer)
        player.equipment.clear(EquipSlot.Hands.index)
        death.slay(player, dragon)
        val without = player.experience.get(Skill.Slayer) - with

        assertTrue(without > 0)
        assertEquals(1.15, with / without, 0.001)
    }

    @ParameterizedTest
    @CsvSource("combat_hood_100,combat_robe_top_80,combat_robe_bottom_20,0.07,true", "combat_hood_100,combat_robe_top_80,combat_robe_bottom_20,0.08,false", "combat_hood_0,combat_robe_top_80,combat_robe_bottom_20,0.0,false", "battle_hood_100,battle_robe_top_100,battle_robe_bottom_100,0.19,true")
    fun `Robes supply combat runes`(hood: String, top: String, bottom: String, roll: Double, supplied: Boolean) {
        val player = createPlayer()
        player.equipment.set(EquipSlot.Hat.index, hood)
        player.equipment.set(EquipSlot.Chest.index, top)
        player.equipment.set(EquipSlot.Legs.index, bottom)
        setRandom(object : FakeRandom() {
            override fun nextDouble() = roll
        })
        val required = mutableMapOf("air_rune" to 2, "chaos_rune" to 1)

        FogWares.supplyRunes(player, required)

        assertEquals(!supplied, required.containsKey("chaos_rune"))
        assertEquals(2, required["air_rune"])
        assertEquals(supplied, player.containsMessage("Your spell draws some of its destructive power from your robes."))
    }

    @Test
    fun `Checking for runes doesn't use the effect of robes`() {
        val player = createPlayer()
        player.experience.set(Skill.Magic, 14000000.0)
        player.levels.clear(Skill.Magic)
        player.equipment.set(EquipSlot.Hat.index, "battle_hood_100")
        player.equipment.set(EquipSlot.Chest.index, "battle_robe_top_100")
        player.equipment.set(EquipSlot.Legs.index, "battle_robe_bottom_100")
        player.inventory.add("air_rune", 10)
        setRandom(object : FakeRandom() {
            override fun nextDouble() = 0.0
        })

        assertFalse(player.hasSpellItems("wind_strike"))
        player.inventory.add("mind_rune")
        assertTrue(player.hasSpellItems("wind_strike"))
        assertFalse(player.containsMessage("Your spell draws some of its destructive power from your robes."))
        assertTrue(player.removeSpellItems("wind_strike"))
        assertEquals(1, player.inventory.count("mind_rune"))
    }
}

package content.bot.behaviour.condition

import WorldTest
import content.bot.behaviour.loadout.LoadoutDefinitions
import content.bot.behaviour.setup.DynamicResolvers
import content.entity.player.bank.bank
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class BotDegradedItemTest : WorldTest() {

    private fun wearing(player: Player, id: String, required: String): Boolean {
        player.equipment.transaction { set(EquipSlot.Chest.index, Item(id)) }
        return BotEquipmentSetup(mapOf(EquipSlot.Chest to BotItem(setOf(required)))).check(player)
    }

    @Test
    fun `Used armour counts until it breaks`() {
        val player = createPlayer(Tile(3200, 3200))
        assertTrue(wearing(player, "torva_platebody", "torva_platebody"))
        assertTrue(wearing(player, "torva_platebody_used", "torva_platebody"))
        assertTrue(wearing(player, "dharoks_platebody_25", "dharoks_platebody"))
        assertFalse(wearing(player, "dharoks_platebody_broken", "dharoks_platebody"))
        assertFalse(wearing(player, "torags_platebody_100", "dharoks_platebody"))
        assertFalse(wearing(player, "", "dharoks_platebody"))
    }

    @Test
    fun `Items out of charges don't count`() {
        assertTrue(BotItem(setOf("amulet_of_glory_4")).matches("amulet_of_glory_4"))
        assertFalse(BotItem(setOf("amulet_of_glory_4")).matches("amulet_of_glory"))
        assertFalse(BotItem(setOf("dragonfire_shield_charged")).matches("dragonfire_shield_uncharged"))
        assertFalse(BotItem(setOf("rune_gauntlets")).matches("worn_out_rune_gauntlets"))
    }

    @Test
    fun `Used armour is kept instead of getting something else`() {
        val player = createPlayer(Tile(3200, 3200))
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence, Skill.Magic, Skill.Ranged)) {
            player.experience.set(skill, Level.experience(skill, 99))
            player.levels.set(skill, 99)
        }
        val loadout = LoadoutDefinitions.get("bounty_magic_high")
        player.equipment.transaction { set(EquipSlot.Chest.index, Item("ahrims_robe_top_100")) }
        player.bank.transaction { set(0, Item("mystic_robe_top_blue")) }
        val bound = loadout.bind(player) { _, _ -> false }.getValue(EquipSlot.Chest)
        assertEquals(setOf("ahrims_robe_top"), bound.ids)
        assertTrue(bound.wornBy(player, EquipSlot.Chest))
    }

    @Test
    fun `Used armour is equipped again from the inventory`() {
        val player = createPlayer(Tile(3200, 3200))
        assertTrue(DynamicResolvers.valid(player, Item("karils_top_50"), BotItem(setOf("karils_top"))))
        assertFalse(DynamicResolvers.valid(player, Item("karils_top_broken"), BotItem(setOf("karils_top"))))
    }
}

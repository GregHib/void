package content.activity.treasure_trails

import WorldTest
import content.entity.player.effect.energy.runEnergy
import interfaceOption
import itemOnItem
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.StepValidator
import org.rsmod.game.pathfinder.collision.CollisionStrategies
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.data.definition.Tables
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.canFit
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random

class ClueRewardsTest : WorldTest() {

    private val tile = Tile(3221, 3218)

    @Test
    fun `Ornament kits fit and come off again`() {
        for (row in Tables.get("ornament_kits").rows()) {
            val player = createPlayer(tile, row.rowId)
            val item = row.item("item")
            val kit = row.item("kit")
            player.inventory.add("shark", 26)
            player.inventory.add(kit)
            player.inventory.add(item)
            player.itemOnItem(26, 27)
            tick()
            assertTrue(player.inventory.contains(row.rowId), row.rowId)
            assertEquals(1, player.inventory.spaces)

            player.inventory.add("shark")
            player.itemOption("Split", row.rowId)
            assertTrue(player.inventory.contains(row.rowId), "${row.rowId} needs space to split")

            player.inventory.transaction { set(player.inventory.indexOf("shark"), null) }
            player.itemOption("Split", row.rowId)
            assertTrue(player.inventory.contains(item))
            assertTrue(player.inventory.contains(kit))
        }
    }

    @Test
    fun `Purple sweets heal and restore energy`() {
        setRandom(Random(0))
        val player = createPlayer(tile)
        player.levels.set(Skill.Constitution, 10)
        player.runEnergy = 1000
        player.inventory.add("purple_sweets", 2)
        player.itemOption("Eat", "purple_sweets")
        tick()
        assertTrue(player.levels.get(Skill.Constitution) in listOf(20, 30, 40))
        assertTrue(player.runEnergy >= 3000)
        assertEquals(1, player.inventory.count("purple_sweets"))
    }

    @Test
    fun `Every teleport scroll leads somewhere`() {
        val steps = get<StepValidator>()
        for (place in listOf("bandit_camp", "lumber_yard", "miscellania", "nardah", "phoenix_lair", "tai_bwo_wannai")) {
            val area = Areas["${place}_teleport"]
            assertTrue(area.any { steps.canFit(it, CollisionStrategies.Normal, 1, 0) }, place)
        }
        val player = createPlayer(tile)
        player.inventory.add("nardah_teleport")
        player.itemOption("Read", "nardah_teleport")
        tick(10)
        assertTrue(player.tile in Areas["nardah_teleport"])
        assertTrue(player.inventory.isEmpty())
    }

    @Test
    fun `Staff emotes need the matching mask`() {
        val masks = mapOf("bat" to "bat_mask", "cat" to "cat_mask", "dragon" to "frost_dragon_mask", "penguin" to "penguin_mask", "wolf" to "wolf_mask")
        for ((animal, mask) in masks) {
            val player = createPlayer(tile, animal)
            val staff = "${animal}_staff"
            val option = (1..5).first { ItemDefinitions.get(staff).getOrNull<String>("worn_option_$it")?.endsWith("-dance") == true }
            player.equipment.set(EquipSlot.Weapon.index, staff)
            player.equipment.set(EquipSlot.Hat.index, if (animal == "bat") "cat_mask" else "bat_mask")
            player.interfaceOption("worn_equipment", "weapon_slot", optionIndex = option, item = Item(staff))
            tick()
            assertFalse(player.delayed, animal)
            player.equipment.set(EquipSlot.Hat.index, mask)
            player.interfaceOption("worn_equipment", "weapon_slot", optionIndex = option, item = Item(staff))
            tick()
            assertTrue(player.delayed, animal)
        }
    }
}

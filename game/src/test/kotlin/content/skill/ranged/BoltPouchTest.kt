package content.skill.ranged

import WorldTest
import containsMessage
import dialogueOption
import interfaceOption
import itemOnItem
import itemOption
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import set
import world.gregs.voidps.engine.client.ui.menu
import world.gregs.voidps.engine.data.definition.VariableDefinitions
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoltPouchTest : WorldTest() {

    @Test
    fun `A slot holds two hundred and fifty five bolts`() {
        val player = owner("iron_bolts" to 200)

        player.store("iron_bolts")
        assertEquals(200, player["bolt_pouch_amount_1", 0])
        assertEquals(0, player.inventory.count("iron_bolts"))

        player.inventory.add("iron_bolts", 100)
        player.store("iron_bolts")
        assertEquals(255, player["bolt_pouch_amount_1", 0])
        assertEquals(45, player.inventory.count("iron_bolts"))

        player.store("iron_bolts")
        assertEquals(255, player["bolt_pouch_amount_1", 0])
        assertEquals(45, player.inventory.count("iron_bolts"))
        assertTrue(player.containsMessage("You can't hold any more of those bolts."))
    }

    @Test
    fun `Only four kinds of bolts fit`() {
        val kinds = listOf("bronze_bolts", "runite_bolts_p++", "ruby_bolts_e", "broad_tipped_bolts", "kebbit_bolts")
        val player = owner(*kinds.map { it to 10 }.toTypedArray())

        kinds.forEach { player.store(it) }

        assertEquals(kinds.take(4), (1..4).map { player["bolt_pouch_$it", ""] })
        assertEquals(10, player.inventory.count("kebbit_bolts"))
    }

    @TestFactory
    fun `Other ammo doesn't fit`() = listOf("bronze_arrow", "bronze_bolts_unf", "bolt_rack").map { ammo ->
        dynamicTest(ammo) {
            val player = owner(ammo to 10)

            player.store(ammo)

            assertEquals(10, player.inventory.count(ammo))
            assertEquals(0, player["bolt_pouch_amount_1", 0])
        }
    }

    @Test
    fun `Take bolts out of the pouch`() {
        val player = owner("iron_bolts" to 50, "steel_bolts" to 60)
        player.store("iron_bolts")
        player.store("steel_bolts")
        player.itemOption("Open", "bolt_pouch")
        tick()
        assertEquals("bolt_pouch", player.menu)

        player.interfaceOption("bolt_pouch", "slot_1", "Remove from Pouch")
        tick()

        assertEquals(50, player.inventory.count("iron_bolts"))
        assertEquals(0, player["bolt_pouch_amount_1", 0])
        assertEquals(60, player["bolt_pouch_amount_2", 0])

        player.inventory.add("bronze_dagger", player.inventory.spaces)
        player.interfaceOption("bolt_pouch", "slot_2", "Remove from Pouch")
        tick()

        assertEquals(60, player["bolt_pouch_amount_2", 0])
        assertEquals(0, player.inventory.count("steel_bolts"))
    }

    @Test
    fun `An emptied slot is used again`() {
        val player = owner("iron_bolts" to 50, "steel_bolts" to 60)
        player.store("iron_bolts")
        player.store("steel_bolts")
        player.itemOption("Open", "bolt_pouch")
        tick()
        player.interfaceOption("bolt_pouch", "slot_1", "Remove from Pouch")
        tick()
        player.inventory.add("mithril_bolts", 5)
        player.store("mithril_bolts")

        assertEquals("mithril_bolts", player["bolt_pouch_1", ""])
        assertEquals("steel_bolts", player["bolt_pouch_2", ""])
    }

    @TestFactory
    fun `Wield bolts from the pouch`() = listOf(
        Triple(Item.EMPTY, Item("iron_bolts", 50), 0),
        Triple(Item("iron_bolts", 10), Item("iron_bolts", 60), 0),
        Triple(Item("bronze_bolts", 10), Item("iron_bolts", 50), 10),
    ).map { (worn, expected, returned) ->
        dynamicTest("while wearing $worn") {
            val player = owner("iron_bolts" to 50)
            player.experience.set(Skill.Ranged, Level.experience(99))
            if (worn.isNotEmpty()) {
                player.equipment.set(EquipSlot.Ammo.index, worn.id, worn.amount)
            }
            player.store("iron_bolts")
            player.itemOption("Open", "bolt_pouch")
            tick()

            player.interfaceOption("bolt_pouch", "slot_1", "Wield Bolts")
            tick()

            assertEquals(expected, player.equipment[EquipSlot.Ammo.index])
            assertEquals(returned, player.inventory.count("bronze_bolts"))
            assertEquals(0, player["bolt_pouch_amount_1", 0])

            player.interfaceOption("bolt_pouch", "ammo", "Unwield Ammo")
            tick()

            assertTrue(player.equipment[EquipSlot.Ammo.index].isEmpty())
            assertEquals(expected.amount, player.inventory.count("iron_bolts"))
        }
    }

    @Test
    fun `Nothing is lost when worn ammo doesn't fit in the inventory`() {
        val player = owner("iron_bolts" to 50)
        player.experience.set(Skill.Ranged, Level.experience(99))
        player.store("iron_bolts")
        player.equipment.set(EquipSlot.Ammo.index, "bronze_bolts", 10)
        player.inventory.add("bronze_dagger", 27)
        player.itemOption("Open", "bolt_pouch")
        tick()

        player.interfaceOption("bolt_pouch", "slot_1", "Wield Bolts")
        tick()

        assertTrue(player.containsMessage("inventory"))
        assertEquals(Item("bronze_bolts", 10), player.equipment[EquipSlot.Ammo.index])
        assertEquals(50, player["bolt_pouch_amount_1", 0])
    }

    @Test
    fun `Wielding bolts needs the level for them`() {
        val player = owner("runite_bolts" to 50)
        player.store("runite_bolts")
        player.itemOption("Open", "bolt_pouch")
        tick()

        player.interfaceOption("bolt_pouch", "slot_1", "Wield Bolts")
        tick()

        assertTrue(player.equipment[EquipSlot.Ammo.index].isEmpty())
        assertEquals(50, player["bolt_pouch_amount_1", 0])
    }

    @Test
    fun `Destroying the pouch drops its bolts`() {
        val player = owner("iron_bolts" to 50, "steel_bolts" to 60)
        player.store("iron_bolts")
        player.store("steel_bolts")

        player.itemOption("Destroy", "bolt_pouch")
        tick()
        player.dialogueOption("confirm")
        tick()

        assertFalse(player.inventory.contains("bolt_pouch"))
        assertEquals(setOf("iron_bolts" to 50, "steel_bolts" to 60), FloorItems.at(emptyTile).map { it.id to it.amount }.toSet())
        assertEquals(0, player["bolt_pouch_amount_1", 0])
        assertEquals(0, player["bolt_pouch_amount_2", 0])
    }

    @Test
    fun `The pouch is lost on death and its bolts are dropped`() {
        val player = owner("iron_bolts" to 50)
        player.store("iron_bolts")

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertFalse(player.inventory.contains("bolt_pouch"))
        val floor = FloorItems.at(emptyTile)
        assertTrue(floor.none { it.id == "bolt_pouch" })
        assertEquals(50, floor.single { it.id == "iron_bolts" }.amount)
        assertEquals(0, player["bolt_pouch_amount_1", 0])
    }

    @Test
    fun `A banked pouch isn't emptied by dying`() {
        val player = owner("iron_bolts" to 50)
        player.store("iron_bolts")
        player.inventory.set(player.inventory.indexOf("bolt_pouch"), "")

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertEquals(50, player["bolt_pouch_amount_1", 0])
    }

    @Test
    fun `The contents are saved`() {
        for (slot in 1..4) {
            assertTrue(VariableDefinitions.get("bolt_pouch_$slot")!!.persistent)
            assertTrue(VariableDefinitions.get("bolt_pouch_amount_$slot")!!.persistent)
        }
    }

    private fun owner(vararg items: Pair<String, Int>): Player {
        val player = createPlayer(emptyTile)
        player.inventory.add("bolt_pouch")
        for ((id, amount) in items) {
            player.inventory.add(id, amount)
        }
        return player
    }

    private fun Player.store(bolts: String) {
        itemOnItem(bolts, "bolt_pouch")
        tick()
    }
}

package content.skill.construction

import FakeRandom
import WorldTest
import containsMessage
import dialogueOption
import itemOnObject
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HouseRepairsTest : WorldTest() {

    @ParameterizedTest
    @CsvSource(
        "repair_bench,broken_arrow,iron_arrow,Fletching,8.0",
        "armour_stand,broken_staff,staff,Crafting,14.0",
        "whetstone,rusty_sword,iron_longsword,Smithing,25.0",
        "armour_stand,damaged_armour,iron_platebody,Smithing,25.0",
        "armour_stand,broken_armour,iron_platelegs,Smithing,25.0",
    )
    fun `Repair broken items`(furniture: String, broken: String, repaired: String, skill: String, xp: Double) {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        val player = createPlayer(emptyTile)
        player.inventory.add(broken)
        val bench = createObject(furniture, emptyTile.addY(1))

        player.itemOnObject(bench, 0)
        tick(5)

        assertEquals(1, player.inventory.count(repaired))
        assertEquals(0, player.inventory.count(broken))
        assertEquals(xp, player.experience.get(Skill.all.first { it.name == skill }))
    }

    @Test
    fun `Items can break beyond repair`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(emptyTile)
        player.inventory.add("rusty_sword")
        val stone = createObject("whetstone", emptyTile.addY(1))

        player.itemOnObject(stone, 0)
        tick(5)

        assertTrue(player.inventory.isEmpty())
        assertEquals(0.0, player.experience.get(Skill.Smithing))
        assertTrue(player.containsMessage("beyond repair"))
    }

    @Test
    fun `Repair benches can't repair swords`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("rusty_sword")
        val bench = createObject("repair_bench", emptyTile.addY(1))

        player.itemOnObject(bench, 0)
        tick(5)

        assertEquals(1, player.inventory.count("rusty_sword"))
    }

    @ParameterizedTest
    @CsvSource(
        "dharoks_helm,broken,1,59700",
        "dharoks_helm,broken,99,30300",
        "dharoks_platebody,broken,99,45450",
        "dharoks_platelegs,broken,99,40400",
        "dharoks_greataxe,broken,1,99500",
        "dharoks_greataxe,50,1,49750",
        "torva_platebody,broken,99,1010000",
    )
    fun `Smithing lowers the price of repairing degraded equipment`(item: String, state: String, level: Int, cost: Int) {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, level)
        player.inventory.transaction { set(0, Item("${item}_$state", if (state == "broken") 1 else 22500)) }
        player.inventory.add("coins", cost)
        val stand = createObject("armour_stand", emptyTile.addY(1))

        player.itemOnObject(stand, 0)
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.count(item))
        assertEquals(0, player.inventory.count("coins"))
    }

    @ParameterizedTest
    @CsvSource("1,49750", "99,25250")
    fun `Recharge a frozen key`(level: Int, price: Int) {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Smithing, level)
        val full = ItemDefinitions.get("frozen_key")["charges", 0]
        player.inventory.transaction { set(0, Item("frozen_key", full - 2)) }
        player.inventory.add("coins", price * 2)
        val stand = createObject("armour_stand", emptyTile.addY(1))

        player.itemOnObject(stand, 0)
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick()

        assertEquals(full, player.inventory.charges(player, 0))
        assertEquals(0, player.inventory.count("coins"))
    }

    @Test
    fun `Can't recharge a full frozen key or without enough coins`() {
        val player = createPlayer(emptyTile)
        val full = ItemDefinitions.get("frozen_key")["charges", 0]
        player.inventory.transaction { set(0, Item("frozen_key", full)) }
        player.inventory.add("coins", 1000)
        val stand = createObject("armour_stand", emptyTile.addY(1))

        player.itemOnObject(stand, 0)
        tickIf { !player.containsMessage("can't be repaired") }
        assertNull(player.dialogue)

        player.inventory.transaction { set(0, Item("frozen_key", 1)) }
        player.itemOnObject(stand, 0)
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.charges(player, 0))
        assertEquals(1000, player.inventory.count("coins"))
    }

    @Test
    fun `Can't repair barrows equipment without enough coins`() {
        val player = createPlayer(emptyTile)
        player.inventory.add("dharoks_helm_25")
        player.inventory.add("coins", 1)
        val stand = createObject("armour_stand", emptyTile.addY(1))

        player.itemOnObject(stand, 0)
        tickIf { player.dialogue == null }
        player.dialogueOption("line1")
        tick()

        assertEquals(1, player.inventory.count("dharoks_helm_25"))
        assertEquals(1, player.inventory.count("coins"))
    }
}

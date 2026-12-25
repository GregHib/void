package content.skill.woodcutting

import FakeRandom
import WorldTest
import containsMessage
import content.entity.player.bank.bank
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import set
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.setRandom

internal class WoodcuttingTest : WorldTest() {

    @Test
    fun `Woodcutting gives log and depletes`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 100)
        val tile = emptyTile.addY(1)
        val tree = createObject("tree", tile)
        player.inventory.add("bronze_hatchet")

        player.objectOption(tree, "Chop down")
        tickIf { player.inventory.spaces >= 27 }

        assertTrue(player.inventory.contains("logs"))
        assertTrue(player.experience.get(Skill.Woodcutting) > 0)
        assertNotEquals(tree.id, GameObjects.getLayer(tile, ObjectLayer.GROUND)?.id)
    }

    @Test
    fun `Magic tree depletes to a stump`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 100)
        val tile = emptyTile.addY(1)
        val tree = createObject("magic_tree", tile)
        player.inventory.add("bronze_hatchet")

        player.objectOption(tree, "Chop down")
        tickIf { !player.inventory.contains("magic_logs") }

        assertEquals("magic_tree_stump", GameObjects.getLayer(tile, ObjectLayer.GROUND)?.id)
    }

    @Test
    fun `Evil tree magic escorts logs to the bank when the inventory is full`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 100)
        player["evil_tree_buff"] = 600
        player.inventory.add("bronze_hatchet", 28)
        val tile = emptyTile.addY(1)
        val tree = createObject("tree", tile)

        player.objectOption(tree, "Chop down")
        tickIf { player.bank.count("logs") == 0 }

        assertTrue(player.bank.count("logs") > 0)
        assertTrue(player.inventory.isFull())
        assertTrue(player.containsMessage("The logs are magically escorted to your bank."))
    }

    @Test
    fun `A full inventory still stops woodcutting without evil tree magic`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 100)
        player.inventory.add("bronze_hatchet", 28)
        val tile = emptyTile.addY(1)
        val tree = createObject("tree", tile)

        player.objectOption(tree, "Chop down")
        tick(10)

        assertEquals(0, player.bank.count("logs"))
        assertTrue(player.containsMessage("Your inventory is too full to hold any more logs."))
    }

    @Test
    fun `Inferno adze burns logs for both experiences`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 99)
        player.levels.set(Skill.Firemaking, 99)
        player.equipment.set(EquipSlot.Weapon.index, "inferno_adze")
        val tree = createObject("tree", emptyTile.addY(1))

        player.objectOption(tree, "Chop down")
        tickIf { player.experience.get(Skill.Firemaking) == 0.0 }

        assertEquals(25.0, player.experience.get(Skill.Woodcutting))
        assertEquals(40.0, player.experience.get(Skill.Firemaking))
        assertEquals(0, player.inventory.count("logs"))
    }

    @Test
    fun `Inferno adze doesn't always burn logs`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until == 100) 30 else 0
        })
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 99)
        player.levels.set(Skill.Firemaking, 99)
        player.equipment.set(EquipSlot.Weapon.index, "inferno_adze")
        val tree = createObject("tree", emptyTile.addY(1))

        player.objectOption(tree, "Chop down")
        tickIf { player.inventory.count("logs") == 0 }

        assertEquals(0.0, player.experience.get(Skill.Firemaking))
    }

    @Test
    fun `Inferno adze is only used over other hatchets when wielded`() {
        val player = createPlayer(emptyTile)
        player.levels.set(Skill.Woodcutting, 99)
        player.levels.set(Skill.Firemaking, 99)
        player.inventory.add("inferno_adze")
        assertEquals("inferno_adze", Hatchet.best(player)?.id)

        player.inventory.add("bronze_hatchet")
        assertEquals("bronze_hatchet", Hatchet.best(player)?.id)

        player.equipment.set(EquipSlot.Weapon.index, "inferno_adze")
        assertEquals("inferno_adze", Hatchet.best(player)?.id)
    }
}

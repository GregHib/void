package content.entity.death

import WorldTest
import content.entity.player.kept.ItemsKeptOnDeath
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class PlayerDeathKeptItemsTest : WorldTest() {

    @Test
    fun `Identical items are each kept on death`() {
        val tile = Tile(3222, 3218)
        val player = createPlayer(tile)
        player.equipment.set(EquipSlot.Chest.index, "rune_platebody")
        player.inventory.add("rune_platebody", 3)
        player.inventory.add("bronze_dagger")
        assertEquals(5, ItemsKeptOnDeath.getAllOrdered(player).size)

        player.levels.set(Skill.Constitution, 0)
        tick(10)

        assertEquals(3, player.inventory.count("rune_platebody"))
        assertFalse(player.inventory.contains("bronze_dagger"))
        assertEquals(0, player.equipment.count)
        assertEquals(listOf("bones", "bronze_dagger", "rune_platebody"), FloorItems.at(tile).map { it.id }.sorted())
    }
}

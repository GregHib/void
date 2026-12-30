package content.skill.dungeoneering

import WorldTest
import content.area.wilderness.daemonheim.DungeoneeringParty
import itemOption
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import world.gregs.voidps.engine.client.command.Commands
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.PlayerRights
import world.gregs.voidps.engine.entity.character.player.equip.equipped
import world.gregs.voidps.engine.entity.character.player.rights
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

class DungeonStartingItemsTest : WorldTest() {

    @ParameterizedTest
    @ValueSource(ints = [1, 30, 40, 50, 60, 70, 80, 90, 99])
    fun `Starting gear is given at every tier`(level: Int) {
        val player = createPlayer(Tile(3449, 3725))
        for (skill in listOf(Skill.Attack, Skill.Defence, Skill.Ranged, Skill.Magic)) {
            player.experience.set(skill, Level.experience(level))
        }

        start(player)

        for (item in listOf("_platelegs", "_rapier", "_battleaxe", "robe_top", "robe_bottom", "_chaps", "_shortbow", "_arrows")) {
            assertTrue(player.inventory.items.any { it.id.endsWith(item) }, "Missing $item at level $level")
        }
    }

    @Test
    fun `Bound items are equipped alongside starting gear`() {
        val player = createPlayer(Tile(3449, 3725))
        player.experience.set(Skill.Magic, Level.experience(30))
        start(player)
        player.itemOption("Option3", "novite_rapier")
        player.itemOption("Option3", "novite_arrows")
        val arrows = player.inventory.count("novite_arrows_bound")

        DungeoneeringParty.leave(player)
        tick(2)
        start(player)

        assertEquals("novite_rapier_bound", player.equipped(EquipSlot.Weapon).id)
        assertEquals("novite_arrows_bound", player.equipped(EquipSlot.Ammo).id)
        assertEquals(arrows, player.equipped(EquipSlot.Ammo).amount)
        assertEquals(1, player.inventory.count("novite_rapier"))
        assertEquals(1, player.inventory.count("wildercress_robe_top"))
        assertEquals(1, player.inventory.count("wildercress_robe_bottom"))
    }

    private fun start(player: Player) {
        player.rights = PlayerRights.Admin
        if (!player.inventory.contains("ring_of_kinship")) {
            player.inventory.add("ring_of_kinship")
        }
        runTest { Commands.call(player, "start_dungeon 1 small 1") }
        tick(3)
    }
}

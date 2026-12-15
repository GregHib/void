package content.minigame.stealing_creation

import WorldTest
import dialogueOption
import interfaceOption
import itemOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import kotlin.test.assertEquals

class SacredClayRewardsTest : WorldTest() {

    @Test
    fun `Proto-tool transforms into a chosen tool and back keeping its charge`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "proto_tool", 1000)

        player.itemOption("Transform", "proto_tool")
        tick()
        player.dialogueOption("line1")

        assertEquals("sacred_clay_pickaxe", player.inventory[0].id)
        assertEquals(1000, player.inventory.charges(player, 0))

        player.itemOption("Revert", "sacred_clay_pickaxe")

        assertEquals("proto_tool", player.inventory[0].id)
        assertEquals(1000, player.inventory.charges(player, 0))
    }

    @Test
    fun `Sacred clay tool doubles experience using its charge`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_hammer", 24450)
        player["clay_tool_used"] = true

        player.exp(Skill.Smithing, 100.0)

        assertEquals(200.0, player.experience.get(Skill.Smithing))
        assertEquals(24350, player.inventory.charges(player, 0))
    }

    @Test
    fun `Sacred clay tool gives no bonus for actions which don't use it`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_hammer", 24450)

        // Smelting earns Smithing experience without a hammer
        player.exp(Skill.Smithing, 100.0)

        assertEquals(100.0, player.experience.get(Skill.Smithing))
        assertEquals(24450, player.inventory.charges(player, 0))
    }

    @Test
    fun `Volatile tool reverts once a tenth of its charge is used`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "volatile_clay_needle", 29340)
        player["clay_tool_used"] = true

        player.exp(Skill.Crafting, 2500.0)

        assertEquals(5500.0, player.experience.get(Skill.Crafting))
        assertEquals("volatile_clay_tool", player.inventory[0].id)
        assertEquals(26340, player.inventory.charges(player, 0))
    }

    @Test
    fun `Reverting a volatile tool loses charge down to the tenth below`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "volatile_clay_hammer", 29000)

        player.itemOption("Revert", "volatile_clay_hammer")

        assertEquals("volatile_clay_tool", player.inventory[0].id)
        assertEquals(26406, player.inventory.charges(player, 0))
    }

    @Test
    fun `Worn sacred clay armour doubles combat experience sharing the drain`() {
        val player = createPlayer(Tile(3142, 3635))
        player.equipment.set(EquipSlot.Hat.index, "sacred_clay_helm", 24450)
        player.equipment.set(EquipSlot.Chest.index, "sacred_clay_platebody", 24450)

        player.exp(Skill.Attack, 100.0)

        assertEquals(200.0, player.experience.get(Skill.Attack))
        assertEquals(24400, player.equipment.charges(player, EquipSlot.Hat.index))
        assertEquals(24400, player.equipment.charges(player, EquipSlot.Chest.index))
    }

    @Test
    fun `A piece of armour that runs out leaves its share of the drain to the rest`() {
        val player = createPlayer(Tile(3142, 3635))
        player.equipment.set(EquipSlot.Hat.index, "sacred_clay_helm", 1)
        player.equipment.set(EquipSlot.Chest.index, "sacred_clay_platebody", 1000)

        player.exp(Skill.Attack, 500.0)

        assertEquals(1000.0, player.experience.get(Skill.Attack))
        assertEquals(0, player.equipment.charges(player, EquipSlot.Hat.index))
        assertEquals(501, player.equipment.charges(player, EquipSlot.Chest.index))
    }

    @Test
    fun `Transforming armour changes every worn piece`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_helm", 24450)
        player.equipment.set(EquipSlot.Chest.index, "sacred_clay_platebody", 24450)

        player.itemOption("Transform", "sacred_clay_helm")
        tick()
        player.dialogueOption("line1")

        assertEquals("sacred_clay_coif", player.inventory[0].id)
        assertEquals("sacred_clay_body", player.equipment[EquipSlot.Chest.index].id)
    }

    @Test
    fun `Recharge a reward for points`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_coif", 100)
        player["stealing_creation_reward_points"] = 25
        player.open("stealing_creation_rewards")

        player.interfaceOption("stealing_creation_rewards", "morphic_head", "Select-reward")
        player.interfaceOption("stealing_creation_rewards", "recharge", "Purchase-reward")

        assertEquals(24450, player.inventory.charges(player, 0))
        assertEquals(5, player["stealing_creation_reward_points", 0])
    }
}

package content.minigame.stealing_creation

import WorldTest
import containsMessage
import content.social.chat.QuickChat
import dialogueOption
import interfaceOption
import itemOption
import messages
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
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

        // Below level 40 the tool gives nothing
        player.exp(Skill.Smithing, 100.0)
        assertEquals(100.0, player.experience.get(Skill.Smithing))
        assertEquals(24450, player.inventory.charges(player, 0))

        // Reaching the level isn't itself a use of the tool
        player["clay_tool_used"] = false
        player.experience.set(Skill.Smithing, LEVEL_40)
        player["clay_tool_used"] = true
        player.exp(Skill.Smithing, 100.0)

        assertEquals(LEVEL_40 + 200.0, player.experience.get(Skill.Smithing))
        assertEquals(24350, player.inventory.charges(player, 0))
    }

    @Test
    fun `Sacred clay tool lasts for the bonus experience configured`() {
        val configured = Settings["stealingCreation.toolBonusExperience", ""]
        Settings.load(mapOf("stealingCreation.toolBonusExperience" to "244500"))
        try {
            val player = createPlayer(Tile(3142, 3635))
            player.inventory.set(0, "sacred_clay_hammer", 24450)
            player.experience.set(Skill.Smithing, LEVEL_40)
            player["clay_tool_used"] = true

            player.exp(Skill.Smithing, 1000.0)
            assertEquals(LEVEL_40 + 2000.0, player.experience.get(Skill.Smithing))
            assertEquals(24350, player.inventory.charges(player, 0))

            // The last charge pays out no more than it's worth
            player.inventory.set(0, "sacred_clay_hammer", 1)
            player.exp(Skill.Smithing, 1000.0)
            assertEquals(LEVEL_40 + 3010.0, player.experience.get(Skill.Smithing))
        } finally {
            Settings.load(mapOf("stealingCreation.toolBonusExperience" to configured))
        }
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
        player.experience.set(Skill.Crafting, LEVEL_40)
        player.inventory.set(0, "volatile_clay_needle", 29340)
        player["clay_tool_used"] = true

        player.exp(Skill.Crafting, 2500.0)

        assertEquals(LEVEL_40 + 5500.0, player.experience.get(Skill.Crafting))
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
    fun `Sacred clay armour lasts for the bonus experience configured`() {
        val configured = Settings["stealingCreation.armourBonusExperience", ""]
        Settings.load(mapOf("stealingCreation.armourBonusExperience" to "244500"))
        try {
            val player = createPlayer(Tile(3142, 3635))
            player.equipment.set(EquipSlot.Hat.index, "sacred_clay_helm", 24450)
            player.equipment.set(EquipSlot.Chest.index, "sacred_clay_platebody", 24450)

            player.exp(Skill.Attack, 1000.0)

            assertEquals(2000.0, player.experience.get(Skill.Attack))
            assertEquals(24400, player.equipment.charges(player, EquipSlot.Hat.index))
            assertEquals(24400, player.equipment.charges(player, EquipSlot.Chest.index))
        } finally {
            Settings.load(mapOf("stealingCreation.armourBonusExperience" to configured))
        }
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
    fun `A worn weapon only becomes a bow with the shield hand free`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_helm", 24450)
        player.equipment.set(EquipSlot.Weapon.index, "sacred_clay_scimitar", 24450)
        player.equipment.set(EquipSlot.Shield.index, "bronze_sq_shield")

        player.itemOption("Transform", "sacred_clay_helm")
        tick()
        player.dialogueOption("line1")

        assertEquals("sacred_clay_coif", player.inventory[0].id)
        assertEquals("sacred_clay_scimitar", player.equipment[EquipSlot.Weapon.index].id)
        assertTrue(player.containsMessage("Your weapon cannot transform into a bow unless your left hand is free."))
    }

    @Test
    fun `Worn armour transforms and shows its charge from the equipment menu`() {
        val player = createPlayer(Tile(3142, 3635))
        player.inventory.set(0, "sacred_clay_helm", 24450)
        player.equipment.set(EquipSlot.Chest.index, "sacred_clay_platebody", 12225)
        val body = player.equipment[EquipSlot.Chest.index]
        fun option(name: String) = (1..5).first { body.def.getOrNull<String>("worn_option_$it") == name }

        player.interfaceOption("worn_equipment", "chest_slot", optionIndex = option("Check"), item = body)
        tick()
        assertTrue(player.containsMessage("This item has 50% of its charges remaining."))

        player.interfaceOption("worn_equipment", "chest_slot", optionIndex = option("Transform"), item = body)
        tick()
        player.dialogueOption("line1")

        assertEquals("sacred_clay_body", player.equipment[EquipSlot.Chest.index].id)
        // Something carried in the same slot number isn't mistaken for the worn piece
        assertEquals("sacred_clay_helm", player.inventory[0].id)
    }

    @Test
    fun `Every worn option a reward has is handled`() {
        val player = createPlayer(Tile(3142, 3635))
        val ids = ItemDefinitions.definitions.map { it.stringId }.filter { (it.startsWith("sacred_clay_") && !it.contains("class")) || it.startsWith("volatile_clay_") }.filter { !it.endsWith("_noted") }.distinct()
        for (id in ids) {
            val def = ItemDefinitions.get(id)
            for (index in 1..5) {
                val option: String = def.getOrNull("worn_option_$index") ?: continue
                player.equipment.set(EquipSlot.Weapon.index, id, 100)
                val before = player.messages.count { it.contains("charges remaining") }
                player.interfaceOption("worn_equipment", "weapon_slot", optionIndex = index, item = player.equipment[EquipSlot.Weapon.index])
                tick()
                assertTrue(player.dialogue != null || player.messages.count { it.contains("charges remaining") } > before) { "$id $option did nothing" }
                player.closeInterfaces()
                tick()
            }
        }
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

    companion object {
        private const val LEVEL_40 = 37224.0
    }

    @Test
    fun `Quick chat tells others how many reward points a player has`() {
        val player = createPlayer(Tile(3142, 3635))
        player["stealing_creation_reward_points"] = 123
        val chat = scripts.filterIsInstance<QuickChat>().single()
        // Phrase 611 names a varbit the 634 cache leaves empty, so the server fills the number in itself
        val data = chat.generateData(player, 611, byteArrayOf())

        assertEquals("I have 123 Stealing Creation Points.", chat.phrases.get(611).buildString(EnumDefinitions.definitions, ItemDefinitions.definitions, data))
    }
}

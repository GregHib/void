package content.minigame.stealing_creation

import FakeRandom
import WorldTest
import containsMessage
import content.social.chat.QuickChat
import continueDialogue
import dialogueOption
import interfaceOnItem
import interfaceOption
import itemOnItem
import itemOnObject
import itemOption
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import world.gregs.voidps.engine.client.ui.closeInterfaces
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.data.Settings
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.EnumDefinitions
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.exp.exp
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.clear
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.random.Random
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

    @TestFactory
    fun `Every reward tool earns bonus experience in its own skill`() = listOf("sacred", "volatile").flatMap { form ->
        val uses = mapOf<String, (Player) -> Unit>(
            "pickaxe" to { player ->
                // Always rolling low mines gems, which earn nothing
                setRandom(Random)
                player.objectOption(createObject("tin_rocks_rock_1", player.tile.addY(1)), "Mine")
                tickIf { !player.inventory.contains("tin_ore") }
            },
            "hatchet" to { player ->
                player.objectOption(createObject("tree", player.tile.addY(1)), "Chop down")
                tickIf { player.inventory.spaces >= 27 }
            },
            "harpoon" to { player ->
                player.npcOption(createNPC("fishing_spot_cage_harpoon_catherby", player.tile.addY(1)), "Harpoon")
                tickIf { player.inventory.spaces >= 27 }
            },
            "butterfly_net" to { player ->
                player.equipment.set(EquipSlot.Weapon.index, player.inventory[0].id, player.inventory.charges(player, 0))
                player.inventory.clear(0)
                player.npcOption(createNPC("ruby_harvest", player.tile.addY(1)), "Catch")
                tick(3)
            },
            "fletching_knife" to { player ->
                player.inventory.add("logs")
                player.itemOnItem(0, 1)
                tick()
                player.dialogueOption(id = "dialogue_skill_creation", component = "choice2")
                tick(3)
            },
            "hammer" to { player ->
                player.tele(Tile(3187, 3426))
                player.inventory.add("bronze_bar")
                player.itemOnObject(GameObjects.find(Tile(3188, 3426), "anvil"), 1)
                tick()
                player.interfaceOption("smithing", "dagger_1", "Make 1 Dagger", optionIndex = 0)
                tick(5)
            },
            "needle" to { player ->
                player.inventory.add("thread")
                player.inventory.add("leather")
                player.itemOnItem(0, 2)
                tick(1)
                player.continueDialogue("dialogue_skill_creation", "choice1")
                tick(3)
            },
        )
        uses.map { (tool, use) ->
            dynamicTest("${form}_clay_$tool") {
                setRandom(object : FakeRandom() {
                    override fun nextInt(until: Int): Int = 0
                })
                val player = createPlayer(emptyTile)
                for (skill in Skill.entries) {
                    player.experience.set(skill, 14_000_000.0)
                }
                val id = "${form}_clay_$tool"
                val full = ItemDefinitions.get(id)["charges", 0]
                player.inventory.set(0, id, full)

                use(player)

                val slot = player.inventory.indexOf(id)
                val charges = if (slot != -1) player.inventory.charges(player, slot) else player.equipment.charges(player, EquipSlot.Weapon.index)
                assertTrue(charges < full, "$id gave no bonus")
            }
        }
    }

    @TestFactory
    fun `Every reward tool is seen being used`() = listOf("sacred", "volatile").flatMap { form ->
        val uses = mapOf<String, Pair<String, (Player) -> Unit>>(
            "pickaxe" to (
                "${form}_clay_pickaxe_swing_low" to { player ->
                    player.objectOption(createObject("tin_rocks_rock_1", player.tile.addY(1)), "Mine")
                }
                ),
            "hatchet" to (
                "${form}_clay_hatchet_chop" to { player ->
                    player.objectOption(createObject("tree", player.tile.addY(1)), "Chop down")
                }
                ),
            "harpoon" to (
                "harpoon_class_5_fish" to { player ->
                    player.npcOption(createNPC("fishing_spot_cage_harpoon_catherby", player.tile.addY(1)), "Harpoon")
                }
                ),
            "hammer" to (
                "smith_item_${form}_clay_hammer" to { player ->
                    player.tele(Tile(3187, 3426))
                    player.inventory.add("bronze_bar")
                    player.itemOnObject(GameObjects.find(Tile(3188, 3426), "anvil"), 1)
                    tick()
                    player.interfaceOption("smithing", "dagger_1", "Make 1 Dagger", optionIndex = 0)
                }
                ),
            "needle" to (
                "craft_leather_${form}_clay_needle" to { player ->
                    player.inventory.add("thread")
                    player.inventory.add("leather")
                    player.itemOnItem(0, 2)
                    tick(1)
                    player.continueDialogue("dialogue_skill_creation", "choice1")
                }
                ),
        )
        uses.map { (tool, use) ->
            dynamicTest("${form}_clay_$tool") {
                val player = createPlayer(emptyTile)
                for (skill in Skill.entries) {
                    player.experience.set(skill, 14_000_000.0)
                }
                val id = "${form}_clay_$tool"
                player.inventory.set(0, id, ItemDefinitions.get(id)["charges", 0])
                val (animation, click) = use
                val expected = AnimationDefinitions.get(animation).id
                assertTrue(expected != -1)

                click(player)

                val seen = mutableSetOf(player.visuals.animation.force)
                repeat(5) {
                    tick()
                    seen.add(player.visuals.animation.force)
                }
                assertTrue(expected in seen, "Expected $expected but saw $seen")
            }
        }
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
    fun `Experience from lamps, quests and utility spells uses no charge`() {
        val player = createPlayer(Tile(3142, 3635))
        for (skill in listOf(Skill.Mining, Skill.Woodcutting, Skill.Attack, Skill.Magic)) {
            player.experience.set(skill, LEVEL_40)
        }
        player.equipment.set(EquipSlot.Hat.index, "sacred_clay_helm", 24450)
        player.inventory.set(0, "sacred_clay_pickaxe", 24450)
        player.inventory.set(1, "sacred_clay_hatchet", 24450)

        player.exp(Skill.Mining, 1300.0)
        player.exp(Skill.Woodcutting, 500.0)
        player.exp(Skill.Attack, 500.0)
        player.inventory.set(2, "steel_platebody")
        player.inventory.add("nature_rune", 1)
        player.inventory.add("fire_rune", 5)
        player.levels.set(Skill.Magic, 99)
        player.interfaceOnItem("modern_spellbook", "high_level_alchemy", item = player.inventory[2], slot = 2)
        tick(3)

        assertEquals(LEVEL_40 + 1300.0, player.experience.get(Skill.Mining))
        assertEquals(LEVEL_40 + 500.0, player.experience.get(Skill.Woodcutting))
        assertEquals(LEVEL_40 + 500.0, player.experience.get(Skill.Attack))
        assertEquals(LEVEL_40 + 65.0, player.experience.get(Skill.Magic))
        assertEquals(24450, player.equipment.charges(player, EquipSlot.Hat.index))
        assertEquals(24450, player.inventory.charges(player, 0))
        assertEquals(24450, player.inventory.charges(player, 1))
    }

    @Test
    fun `Hitting something with sacred clay armour on doubles the experience`() {
        setRandom(Random(4))
        val player = createPlayer(Tile(3259, 3255))
        player.equipment.set(EquipSlot.Hat.index, "sacred_clay_helm", 24450)
        player.levels.set(Skill.Attack, 99)
        player.levels.set(Skill.Strength, 99)
        val startingConstitution = player.experience.get(Skill.Constitution)
        val target = createNPC("cow_default", player.tile.addY(2))

        player.npcOption(target, "Attack")
        tickIf(50) { player.experience.get(Skill.Attack) == 0.0 }

        val used = 24450 - player.equipment.charges(player, EquipSlot.Hat.index)
        val earned = player.experience.get(Skill.Attack) + player.experience.get(Skill.Constitution) - startingConstitution
        assertTrue(used > 0)
        assertEquals(earned / 2, used * 1.0, 2.0)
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

        player["clay_tool_used"] = true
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

            player["clay_tool_used"] = true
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

        player["clay_tool_used"] = true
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

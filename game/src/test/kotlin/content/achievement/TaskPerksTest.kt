package content.achievement

import FakeRandom
import WorldTest
import containsMessage
import content.area.misthalin.lumbridge.castle.Hamper
import content.entity.combat.Target
import content.entity.player.bank.bank
import content.entity.player.effect.energy.MAX_RUN_ENERGY
import content.entity.player.effect.energy.runEnergy
import dialogueOption
import intEntry
import interfaceOption
import itemOnItem
import itemOnObject
import itemOption
import npcOption
import objectOption
import org.junit.jupiter.api.Test
import set
import skipDialogues
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.client.variable.stop
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.data.definition.ItemDefinitions
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.inv.remove
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TaskPerksTest : WorldTest() {

    private fun Player.level(skill: Skill, level: Int) {
        experience.set(skill, Level.experience(skill, level))
        levels.set(skill, level)
    }

    private fun Player.reward(vararg sets: String) = sets.forEach { addVarbit("task_rewards_claimed", it) }

    private fun Player.wornOption(option: String, slot: String, item: String) {
        val index = (1..5).first { ItemDefinitions.get(item).getOrNull<String>("worn_option_$it") == option }
        interfaceOption("worn_equipment", slot, "*", index, Item(item))
    }

    @Test
    fun `Daily perks reset at midnight`() {
        val player = createPlayer(emptyTile)
        setCurrentTime { TimeUnit.DAYS.toMillis(5) + 1000 }

        assertTrue(player.useDailyPerk("geoffrey_flax", 3, amount = 2))
        assertFalse(player.useDailyPerk("geoffrey_flax", 3, amount = 2))
        assertTrue(player.useDailyPerk("geoffrey_flax", 3))
        assertEquals(3, player.dailyPerkUsed("geoffrey_flax"))

        setCurrentTime { TimeUnit.DAYS.toMillis(6) }
        assertEquals(0, player.dailyPerkUsed("geoffrey_flax"))
        assertTrue(player.useDailyPerk("geoffrey_flax", 3))
    }

    @Test
    fun `Falador shield restores prayer once a day`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Prayer, 40)
        player.levels.set(Skill.Prayer, 10)
        player.inventory.add("falador_shield_1")

        player.itemOption("Prayer-restore", "falador_shield_1")
        tick()
        assertEquals(20, player.levels.get(Skill.Prayer))

        player.itemOption("Prayer-restore", "falador_shield_1")
        tick()
        assertEquals(20, player.levels.get(Skill.Prayer))
    }

    @Test
    fun `Ardougne farm teleport is once a day until the fourth cloak`() {
        for ((cloak, twice) in listOf("ardougne_cloak_2" to false, "ardougne_cloak_4" to true)) {
            val player = createPlayer(emptyTile)
            player.inventory.add(cloak)
            fun teleport() {
                player.itemOption("Teleports", cloak)
                tick()
                player.dialogueOption(2)
                tick(9)
            }
            teleport()
            assertTrue(player.tile in Areas["ardougne_farm_teleport"], "Was at ${player.tile}")
            player.itemOption("Teleports", cloak)
            tick()
            player.dialogueOption(1)
            tick(9)
            assertTrue(player.tile in Areas["ardougne_monastery_teleport"], "Was at ${player.tile}")
            teleport()
            assertEquals(twice, player.tile in Areas["ardougne_farm_teleport"])
        }
    }

    @Test
    fun `Explorer's ring casts alchemy without runes`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Magic, 21)
        player.inventory.add("explorers_ring_2")
        player.inventory.add("rune_dagger", 2)

        player.itemOption("Low-alchemy", "explorers_ring_2", optionIndex = 1)
        tick()
        player.interfaceOption("item_select", "items", "Select", item = Item("rune_dagger"), slot = 1)
        tick(4)

        assertEquals(1, player.inventory.count("rune_dagger"))
        assertTrue(player.inventory.count("coins") > 0)
        assertEquals(1, player.dailyPerkUsed("explorers_ring_low_level_alchemy"))

        player.dec("explorers_ring_low_level_alchemy_daily", 1)
        player.useDailyPerk("explorers_ring_low_level_alchemy", 30, 30)
        player.interfaceOption("item_select", "items", "Select", item = Item("rune_dagger"), slot = 2)
        tick(4)
        assertEquals(1, player.inventory.count("rune_dagger"))
    }

    @Test
    fun `Naff sells more battlestaves to those who finished tasks`() {
        val player = createPlayer(emptyTile)
        player.reward("varrock_easy")
        player.inventory.add("coins", 1_000_000)
        val naff = createNPC("naff", emptyTile.addX(1))

        player.npcOption(naff, "Buy-battlestaves")
        tick(2)
        player.skipDialogues()
        player.intEntry(100)
        player.skipDialogues()

        assertEquals(16, player.inventory.count("battlestaff_noted"))
        player.npcOption(naff, "Buy-battlestaves")
        tick(2)
        player.skipDialogues()
        assertEquals(16, player.inventory.count("battlestaff_noted"))
    }

    @Test
    fun `Skull sceptres have more charges when made in Varrock armour`() {
        for ((armour, charges) in listOf("" to 5, "varrock_armour_1" to 10)) {
            val player = createPlayer(emptyTile)
            player.equipment.set(EquipSlot.Chest.index, armour)
            player.inventory.add("strange_skull", "runed_sceptre")

            player.itemOnItem("strange_skull", "runed_sceptre")
            tick(3)

            assertEquals(charges, player.inventory[player.inventory.indexOf("skull_sceptre")].charges())
        }
    }

    @Test
    fun `Coal truck size comes from finished tasks`() {
        val truck = createObject("coal_truck", emptyTile.addX(1))
        val player = createPlayer(emptyTile)
        player.reward("seers_village_easy", "seers_village_medium", "seers_village_hard", "seers_village_elite")
        player.inventory.add("coal", 28)

        player.itemOnObject(truck, 0)
        tick(4)

        assertEquals(28, player.bank.count("coal"))
        assertEquals(28, player.dailyPerkUsed("coal_truck_bank"))
        assertEquals(0, player.inventory.count("coal"))
    }

    @Test
    fun `Varrock teleport can be changed to the Grand Exchange`() {
        val player = createPlayer(emptyTile)
        player.reward("varrock_easy")
        val rat = createNPC("rat_burgiss", emptyTile.addX(1))
        player.npcOption(rat, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()
        assertTrue(player["varrock_teleport_toggled", false])

        player.inventory.add("varrock_teleport")
        player.itemOption("Break", "varrock_teleport")
        tick(9)

        assertTrue(player.tile in Areas["varrock_teleport_grand_exchange"], "Was at ${player.tile}")
    }

    @Test
    fun `Daily flax from Geoffrey`() {
        val player = createPlayer(emptyTile)
        player.reward("seers_village_easy", "seers_village_medium")
        val geoffrey = createNPC("geoffrey_sorcerers_tower", emptyTile.addX(1))
        repeat(2) {
            player.npcOption(geoffrey, "Talk-to")
            tick(2)
            player.skipDialogues()
        }

        assertEquals(60, player.inventory.count("flax_noted"))
    }

    @Test
    fun `Slippery log needs the fourth sea boots`() {
        val player = createPlayer(Tile(2417, 10185))
        val log = GameObjects.find(Tile(2417, 10184), "jatizso_mine_slippery_log")
        player.objectOption(log, "Walk-on")
        tick(8)
        assertEquals(10185, player.tile.y)

        player.equipment.set(EquipSlot.Feet.index, "fremennik_sea_boots_4")
        player.objectOption(log, "Walk-on")
        tick(10)

        assertEquals(Tile(2417, 10181), player.tile)
    }

    @Test
    fun `Broken pier needs the second sea boots`() {
        val player = createPlayer(Tile(2573, 3861))
        val pier = GameObjects.find(Tile(2573, 3862), "miscellania_broken_pier")
        player.objectOption(pier, "Step")
        tick(5)
        assertTrue(player.tile.x < 2575)

        player.equipment.set(EquipSlot.Feet.index, "fremennik_sea_boots_2")
        player.objectOption(pier, "Step")
        tick(8)
        assertEquals(Tile(2576, 3862), player.tile)
        player.objectOption(pier, "Step")
        tick(8)

        assertEquals(Tile(2573, 3862), player.tile)
    }

    @Test
    fun `The Lady of the Lake enhances Excalibur`() {
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Hat.index, "seers_headband_3")
        player.inventory.add("excalibur")
        val lady = createNPC("lady_of_the_lake", emptyTile.addX(1))

        player.npcOption(lady, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(1, player.inventory.count("enhanced_excalibur"))
    }

    @Test
    fun `Convert the castle altar to Zaros`() {
        val player = createPlayer(Tile(2982, 3344, 2))
        player.inventory.add("ancient_hymnal")
        val altar = GameObjects.find(Tile(2982, 3345, 2), "prayer_altar_falador_castle")
        player.itemOnObject(altar, 0)
        tick(2)
        assertEquals("prayer_altar_normal", altar.def(player).stringId)

        player.reward("falador_elite")
        player.itemOnObject(altar, 0)
        tick(2)

        assertEquals("prayer_altar_zaros", altar.def(player).stringId)
    }

    @Test
    fun `Food hampers`() {
        val player = createPlayer(emptyTile)
        Hamper.fill(player)
        assertEquals(1, player.inventory.count("hamper"))

        player.itemOption("Empty", "hamper")
        tick()

        val food = listOf("plain_pizza", "lobster", "tuna", "swordfish").sumOf { player.inventory.count(it) }
        assertTrue(food in 4..8, "Had $food")
        assertEquals(0, player.inventory.count("hamper"))
        assertNotEquals(0, food)
    }

    @Test
    fun `Explorer's ring asks before casting alchemy on valuable items`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Magic, 21)
        player.inventory.add("explorers_ring_2", "dragon_med_helm")

        for ((option, helms) in listOf(2 to 1, 1 to 0)) {
            player.itemOption("Low-alchemy", "explorers_ring_2", optionIndex = 1)
            tick()
            player.interfaceOption("item_select", "items", "Select", item = Item("dragon_med_helm"), slot = 1)
            tick()
            assertEquals(1, player.inventory.count("dragon_med_helm"))
            player.dialogueOption(option)
            tick(4)
            assertEquals(helms, player.inventory.count("dragon_med_helm"))
            assertEquals(1 - helms, player.dailyPerkUsed("explorers_ring_low_level_alchemy"))
        }
    }

    @Test
    fun `Explorer's ring can't alch untradeable items which are destroyed`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Magic, 21)
        player.inventory.add("explorers_ring_2")

        player.itemOption("Low-alchemy", "explorers_ring_2", optionIndex = 1)
        tick()
        player.interfaceOption("item_select", "items", "Select", item = Item("explorers_ring_2"), slot = 0)
        tick(4)

        assertEquals(1, player.inventory.count("explorers_ring_2"))
        assertEquals(0, player.dailyPerkUsed("explorers_ring_low_level_alchemy"))
    }

    @Test
    fun `Older skull sceptres keep their charges when another is made`() {
        val player = createPlayer(emptyTile)
        player.inventory.transaction { set(0, Item("skull_sceptre", 3)) }
        player.inventory.add("strange_skull", "runed_sceptre")

        player.itemOnItem("strange_skull", "runed_sceptre")
        tick(3)

        val charges = player.inventory.items.filter { it.id == "skull_sceptre" }.map { it.charges() }
        assertEquals(listOf(3, 5), charges)
    }

    @Test
    fun `The Lady of the Lake returns the sword which was lost`() {
        for ((option, sword) in listOf(1 to "enhanced_excalibur", 2 to "excalibur")) {
            val player = createPlayer(emptyTile)
            player["merlins_crystal"] = "completed"
            player.reward("seers_village_hard")
            player.inventory.add("coins", 500)
            val lady = createNPC("lady_of_the_lake", emptyTile.addX(1))

            player.npcOption(lady, "Talk-to")
            tick(2)
            player.skipDialogues()
            player.dialogueOption(3)
            player.skipDialogues()
            player.dialogueOption(option)
            player.skipDialogues()

            assertEquals(1, player.inventory.count(sword))
            assertEquals(0, player.inventory.count("coins"))
        }
    }

    @Test
    fun `Lever protection stops fighting both ways`() {
        val wilderness = Tile(3154, 3923)
        val player = createPlayer(wilderness)
        val other = createPlayer(wilderness.addX(1))
        for (skill in listOf(Skill.Attack, Skill.Strength, Skill.Defence)) {
            player.level(skill, 60)
            other.level(skill, 60)
        }
        assertTrue(Target.attackable(player, other))

        player.start("wilderness_lever_immunity", 17)

        assertFalse(Target.attackable(player, other))
        assertFalse(Target.attackable(other, player))
        player.stop("wilderness_lever_immunity")
        assertTrue(Target.attackable(player, other))
    }

    @Test
    fun `Reward teleports don't work in the Mage Training Arena`() {
        for ((item, option) in listOf("explorers_ring_3" to "Cabbage-port", "ardougne_cloak_1" to "Teleport")) {
            val player = createPlayer(emptyTile)
            player.inventory.add(item)
            player["mage_training_arena_room"] = "enchanting"

            player.itemOption(option, item)
            tick(9)

            assertEquals(emptyTile, player.tile, item)
            assertTrue(player.containsMessage("You can't teleport out of the training arena!"), item)
        }
    }

    @Test
    fun `Explorer's ring restores run energy as many times a day as its level`() {
        setCurrentTime { TimeUnit.DAYS.toMillis(5) }
        for ((level, uses) in listOf(1 to 1, 2 to 2, 3 to 3, 4 to 3)) {
            val player = createPlayer(emptyTile)
            val ring = "explorers_ring_$level"
            player.inventory.add(ring)
            repeat(uses) {
                player.runEnergy = 0
                player.itemOption("Run-replenish", ring)
                tick()
                assertTrue(player.runEnergy >= MAX_RUN_ENERGY / 2, "$ring use $it")
            }
            player.runEnergy = 0
            player.itemOption("Run-replenish", ring)
            tick()
            assertTrue(player.runEnergy < MAX_RUN_ENERGY / 2, "$ring had too many uses")
        }
    }

    @Test
    fun `Explorer's ring is recharged the next day without logging out`() {
        setCurrentTime { TimeUnit.DAYS.toMillis(5) }
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Ring.index, "explorers_ring_1")
        player.wornOption("Run-replenish", "ring_slot", "explorers_ring_1")
        tick()
        assertEquals(1, player.dailyPerkUsed("explorers_ring_run"))

        setCurrentTime { TimeUnit.DAYS.toMillis(6) }
        player.runEnergy = 0
        player.wornOption("Run-replenish", "ring_slot", "explorers_ring_1")
        tick()
        assertTrue(player.runEnergy >= MAX_RUN_ENERGY / 2)
    }

    @Test
    fun `Falador shield finds the mole anywhere in its lair`() {
        for (mole in NPCs.filter { it.id == "giant_mole" }) {
            NPCs.remove(mole)
        }
        tick()
        val player = createPlayer(emptyTile)
        player.equipment.set(EquipSlot.Shield.index, "falador_shield_4")
        fun find() {
            player.wornOption("Find-mole", "shield_slot", "falador_shield_4")
            tick()
        }
        find()
        assertTrue(player.containsMessage("You need to be in the giant mole's lair"))

        player.tele(1752, 5237)
        tick(2)
        find()
        assertTrue(player.containsMessage("Your shield can't find the giant mole"))

        val mole = createNPC("giant_mole", Tile(1752, 5150))
        assertNotEquals(player.tile.regionLevel, mole.tile.regionLevel)
        find()
        assertTrue(player.containsMessage("Your shield points to the south"))
    }

    @Test
    fun `Keeping the runes of bones to bananas needs runes to keep`() {
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int) = 1
        })
        val player = createPlayer(emptyTile)
        player.reward("lumbridge_draynor_hard")
        player.level(Skill.Magic, 15)
        player.inventory.add("bones")
        player.interfaceOption("modern_spellbook", "bones_to_bananas", "Cast")
        tick(2)
        assertEquals(1, player.inventory.count("bones"))
        assertEquals(0, player.dailyPerkUsed("bones_to_bananas"))

        player.inventory.add("nature_rune", 12)
        player.inventory.add("earth_rune", 24)
        player.inventory.add("water_rune", 24)
        repeat(12) {
            player.interfaceOption("modern_spellbook", "bones_to_bananas", "Cast")
            tick(2)
            assertEquals(1, player.inventory.count("banana"))
            player.inventory.remove("banana")
            player.inventory.add("bones")
        }
        assertEquals(10, player.dailyPerkUsed("bones_to_bananas"))
        assertEquals(10, player.inventory.count("nature_rune"))
    }

    @Test
    fun `A free bolt enchant isn't used up when there's no room`() {
        val player = createPlayer(emptyTile)
        player.level(Skill.Magic, 49)
        player.equipment.set(EquipSlot.Chest.index, "varrock_armour_4")
        player.inventory.add("ruby_bolts", 20)
        player.inventory.add("shark", 27)
        player.open("enchant_crossbow_bolts")
        player.interfaceOption("enchant_crossbow_bolts", "ruby", "Enchant 1 stack of ")
        tick(2)
        assertEquals(20, player.inventory.count("ruby_bolts"))
        assertEquals(0, player.dailyPerkUsed("bolt_enchant"))

        player.inventory.remove("shark")
        player.interfaceOption("enchant_crossbow_bolts", "ruby", "Enchant 1 stack of ")
        tick(2)
        assertEquals(10, player.inventory.count("ruby_bolts_e"))
        assertEquals(1, player.dailyPerkUsed("bolt_enchant"))
    }
}

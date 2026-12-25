package content.achievement

import WorldTest
import content.area.misthalin.lumbridge.castle.Hamper
import content.entity.player.bank.bank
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
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.item.Item
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.charges
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.timer.setCurrentTime
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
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
        player.inventory.add("rune_longsword", 2)

        player.itemOption("Low-alchemy", "explorers_ring_2")
        tick()
        player.interfaceOption("item_select", "items", "Select", item = Item("rune_longsword"), slot = 1)
        tick(4)

        assertEquals(1, player.inventory.count("rune_longsword"))
        assertTrue(player.inventory.count("coins") > 0)
        assertEquals(1, player.dailyPerkUsed("explorers_ring_low_level_alchemy"))

        player.dec("explorers_ring_low_level_alchemy_daily", 1)
        player.useDailyPerk("explorers_ring_low_level_alchemy", 30, 30)
        player.interfaceOption("item_select", "items", "Select", item = Item("rune_longsword"), slot = 2)
        tick(4)
        assertEquals(1, player.inventory.count("rune_longsword"))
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
}

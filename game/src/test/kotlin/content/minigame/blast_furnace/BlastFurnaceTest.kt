package content.minigame.blast_furnace

import FakeRandom
import WorldTest
import containsMessage
import content.entity.player.effect.energy.runEnergy
import dialogueOption
import interfaceOption
import itemOnNpc
import itemOnObject
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import skipDialogues
import walk
import world.gregs.voidps.engine.client.ui.dialogue
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.client.variable.hasClock
import world.gregs.voidps.engine.client.variable.start
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.character.player.Players
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.character.player.skill.level.Level
import world.gregs.voidps.engine.entity.obj.GameObject
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.VisualMask
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class BlastFurnaceTest : WorldTest() {

    private lateinit var foreman: NPC

    @BeforeEach
    fun setup() {
        // Nothing breaks unless a test asks for it
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        foreman = createNPC("blast_furnace_foreman", Tile(1944, 4958))
    }

    @Test
    fun `Stairs lead in and out for free`() {
        val player = createPlayer(Tile(2931, 10198))
        player.objectOption(GameObjects.find(Tile(2930, 10196), "blast_furnace_stairs_down"), "Climb-down")
        tickIf { player.tile.y > 5000 }

        player.objectOption(GameObjects.find(Tile(1939, 4956), "blast_furnace_stairs_up"), "Climb-up")
        tickIf { player.tile.y < 5000 }

        assertEquals(Tile(2931, 10197), player.tile)
    }

    @Test
    fun `Ore can't be smelted below level 60 without paying`() {
        val player = smith(59)
        player.levels.set(Skill.Smithing, 65)
        player.inventory.add("iron_ore", 5)

        player.itemOnObject(belt, 0)
        tick(3)

        assertEquals(5, player.inventory.count("iron_ore"))
    }

    @Test
    fun `Paying the foreman allows ten minutes of smelting`() {
        val player = smith(59)
        player.inventory.add("coins", 2500)
        player.inventory.add("iron_ore", 5)
        askToSmelt(player)
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("coins"))
        player.itemOnObject(belt, player.inventory.indexOf("iron_ore"))
        tickIf { player.inventory.contains("iron_ore") }
        tick(1000)
        assertFalse(player.hasClock("blast_furnace_paid"))
    }

    @Test
    fun `Foreman halves his fee for a charming player`() {
        val player = smith(59)
        player.inventory.add("coins", 1250)
        player.equipment.set(EquipSlot.Ring.index, "ring_of_charos_a")
        askToSmelt(player)
        player.dialogueOption(3)
        player.skipDialogues()

        assertEquals(0, player.inventory.count("coins"))
        assertTrue(player.hasClock("blast_furnace_paid"))
    }

    @Test
    fun `Foreman doesn't let players in without enough coins`() {
        val player = smith(59)
        player.inventory.add("coins", 2499)
        askToSmelt(player)
        player.dialogueOption(1)
        player.skipDialogues()

        assertEquals(2499, player.inventory.count("coins"))
        assertFalse(player.hasClock("blast_furnace_paid"))
    }

    @Test
    fun `Ore only moves along the belt while someone pedals`() {
        val player = smith(60)
        player.inventory.add("iron_ore", 10)
        putOre(player)
        tick(10)
        assertEquals(10, player["blast_furnace_belt_iron_ore", 0])
        val npc = assertNotNull(NPCs.findOrNull(Tile(1942, 4966), "iron_ore_blast_furnace")).let { NPCs.find(Tile(1942, 4966), "iron_ore_blast_furnace") }

        val worker = worker(Skill.Agility, Tile(1948, 4966))
        worker.objectOption(pedals, "Pedal")
        tickIf { player["blast_furnace_iron_ore", 0] == 0 }

        assertEquals(10, player["blast_furnace_iron_ore", 0])
        assertEquals(0, player["blast_furnace_belt_iron_ore", 0])
        assertEquals(Tile(1942, 4963), npc.tile)
        assertTrue(worker.experience.get(Skill.Agility) > Level.experience(Skill.Agility, 30))
        assertTrue(worker.runEnergy < 10000)
    }

    @Test
    fun `Ore on the belt is kept after logging out`() {
        val player = smith(60)
        player.inventory.add("coal", 10)
        putOre(player)
        assertNotNull(NPCs.findOrNull(Tile(1942, 4966), "coal_blast_furnace"))

        Despawn.player(player)
        tick()
        assertNull(NPCs.findOrNull(Tile(1942, 4966), "coal_blast_furnace"))
        assertEquals(10, player["blast_furnace_belt_coal", 0])
    }

    @Test
    fun `Disconnecting right after placing ore doesn't leave it on the belt`() {
        val player = smith(60)
        player.inventory.add("coal", 10)
        player.objectOption(belt, "Put-ore-on")
        tickIf { player.dialogue == null }
        player.dialogueOption(1)
        Despawn.player(player)
        Players.remove(player)
        tick(2)

        assertTrue(NPCs.none { it.id == "coal_blast_furnace" })
        assertEquals(10, player["blast_furnace_belt_coal", 0])
    }

    @Test
    fun `No more ore is smelted than was on the belt`() {
        val player = smith(60)
        player.inventory.add("coal", 10)
        putOre(player)
        player["blast_furnace_belt_coal"] = 4
        worker(Skill.Agility, Tile(1948, 4966)).objectOption(pedals, "Pedal")
        tickIf { NPCs.any { it.id == "coal_blast_furnace" } }

        assertEquals(4, player["blast_furnace_coal", 0])
    }

    @Test
    fun `Furnace takes 201 coal and 28 ore`() {
        val player = smith(60)
        player["blast_furnace_coal"] = 190
        player["blast_furnace_iron_ore"] = 20
        player.inventory.add("coal", 14)
        player.inventory.add("mithril_ore", 14)
        putOre(player)

        assertEquals(11, player["blast_furnace_belt_coal", 0])
        assertEquals(8, player["blast_furnace_belt_mithril_ore", 0])
        assertEquals(3, player.inventory.count("coal"))
        assertEquals(6, player.inventory.count("mithril_ore"))
    }

    @Test
    fun `Bars have to be collected before adding more of their ore`() {
        val player = smith(60)
        player["blast_furnace_mithril_bar"] = 28
        player.inventory.add("mithril_ore", 5)
        putOre(player)

        assertEquals(5, player.inventory.count("mithril_ore"))
        assertTrue(player.containsMessage("You should collect your bars before making any more."))
    }

    @ParameterizedTest
    @CsvSource("mithril_ore,mithril_bar,2", "adamantite_ore,adamant_bar,3", "runite_ore,rune_bar,4", "iron_ore,steel_bar,1")
    fun `Smelting takes half the usual coal`(ore: String, bar: String, coal: Int) {
        val player = smith(99)
        player["blast_furnace_$ore"] = 10
        player["blast_furnace_coal"] = 10 * coal + 1
        smelt()

        assertEquals(10, player["blast_furnace_$bar", 0])
        assertEquals(1, player["blast_furnace_coal", 0])
        assertEquals(0, player["blast_furnace_$ore", 0])
        assertEquals("hot", player["blast_furnace_dispenser", "empty"])
    }

    @Test
    fun `Bronze needs both ores and leaves the spare`() {
        val player = smith(60)
        player["blast_furnace_copper_ore"] = 5
        player["blast_furnace_tin_ore"] = 3
        smelt()

        assertEquals(3, player["blast_furnace_bronze_bar", 0])
        assertEquals(2, player["blast_furnace_copper_ore", 0])
    }

    @Test
    fun `Iron becomes steel until the coal runs out`() {
        val player = smith(60)
        player["blast_furnace_iron_ore"] = 28
        player["blast_furnace_coal"] = 10
        smelt()

        assertEquals(10, player["blast_furnace_steel_bar", 0])
        assertEquals(18, player["blast_furnace_iron_bar", 0])
    }

    @Test
    fun `Coal still needed is shown for waiting ore`() {
        val player = smith(60)
        player["blast_furnace_mithril_ore"] = 10
        player["blast_furnace_coal"] = 6
        smelt()

        assertEquals(3, player["blast_furnace_mithril_bar", 0])
        assertEquals(7, player["blast_furnace_mithril_ore", 0])
        assertEquals(14, player["blast_furnace_coal_required", 0])
    }

    @Test
    fun `Goldsmith gauntlets give their bonus`() {
        val player = smith(60)
        player.equipment.set(EquipSlot.Hands.index, "goldsmith_gauntlets")
        player["blast_furnace_gold_ore"] = 10
        val before = player.experience.get(Skill.Smithing)
        smelt()

        assertEquals(562.0, player.experience.get(Skill.Smithing) - before, 0.01)
    }

    @Test
    fun `Only helpers get experience for others' bars`() {
        val player = smith(60)
        val helper = createPlayer(Tile(1945, 4960), "helper")
        val idle = createPlayer(Tile(1946, 4960), "idle")
        helper.objectOption(GameObjects.find(Tile(1945, 4961), "blast_furnace_gauge"), "Read")
        tick(2)
        assertTrue(helper.hasOpen("blast_furnace_gauge"))
        player["blast_furnace_iron_ore"] = 1
        smelt()

        assertEquals(1.5, helper.experience.get(Skill.Smithing))
        assertEquals(0.0, idle.experience.get(Skill.Smithing))
    }

    @ParameterizedTest
    @CsvSource("blast_furnace_drive_belt,1944,4967", "blast_furnace_cogs,1945,4967", "blast_furnace_pot_pipe,1943,4961", "blast_furnace_pump_pipe,1947,4961")
    fun `Broken parts stop smelting until repaired`(part: String, x: Int, y: Int) {
        val tile = Tile(x, y)
        GameObjects.find(tile, part).replace("${part}_broken")
        val player = smith(60)
        player["blast_furnace_iron_ore"] = 5
        smelt()
        assertEquals(5, player["blast_furnace_iron_ore", 0])

        val crafter = worker(Skill.Crafting, tile.addY(if (y == 4961) -1 else 1))
        crafter.inventory.add("hammer")
        crafter.objectOption(GameObjects.find(tile, "${part}_broken"), "Repair")
        tickIf { GameObjects.findOrNull(tile, part) == null }

        assertEquals(50.0, crafter.experience.get(Skill.Crafting) - Level.experience(Skill.Crafting, 30), 0.1)
        smelt()
        assertEquals(5, player["blast_furnace_iron_bar", 0])
    }

    @Test
    fun `Pedalling breaks parts and then earns nothing`() {
        setRandom(FakeRandom())
        val worker = worker(Skill.Agility, Tile(1948, 4966))
        worker.objectOption(pedals, "Pedal")
        tick(4)
        assertTrue(BlastFurnace.gearsBroken())

        val xp = worker.experience.get(Skill.Agility)
        tick(5)
        assertEquals(xp, worker.experience.get(Skill.Agility))
        assertTrue(worker.hasClock("blast_furnace_pedalling"))
    }

    @Test
    fun `Only one player can use a station at once`() {
        val first = worker(Skill.Strength, Tile(1951, 4961))
        val pump = GameObjects.find(Tile(1950, 4961), "blast_furnace_pump")
        first.objectOption(pump, "Operate")
        tick(4)
        assertNull(GameObjects.findOrNull(Tile(1950, 4961), "blast_furnace_pump"))
        assertEquals(Tile(1950, 4961), first.tile)

        first.walk(Tile(1952, 4961))
        tick(5)
        assertNotNull(GameObjects.findOrNull(Tile(1950, 4961), "blast_furnace_pump"))
        assertFalse(first.hasClock("blast_furnace_pumping"))

        first.start("blast_furnace_pumping", 50)
        val second = worker(Skill.Strength, Tile(1951, 4961), "second")
        second.objectOption(pump, "Operate")
        tick(3)
        assertEquals(Tile(1951, 4961), second.tile)
    }

    @Test
    fun `Pumping heats the furnace faster the more coke there is`() {
        val worker = worker(Skill.Strength, Tile(1951, 4961))
        worker.objectOption(GameObjects.find(Tile(1950, 4961), "blast_furnace_pump"), "Operate")
        tick(5)
        assertEquals(0, BlastFurnace.temperature(foreman))
        val before = worker.experience.get(Skill.Strength)

        foreman["blast_furnace_coke"] = 30
        tick(5)
        assertEquals(15, BlastFurnace.temperature(foreman))
        assertNotNull(GameObjects.findOrNull(Tile(1948, 4963), "blast_furnace_stove_full"))
        assertEquals(10.0, worker.experience.get(Skill.Strength) - before, 0.01)
    }

    @Test
    fun `Overheating hurts the player pumping`() {
        val worker = worker(Skill.Strength, Tile(1951, 4961))
        worker.experience.set(Skill.Constitution, Level.experience(Skill.Constitution, 500))
        worker.levels.set(Skill.Constitution, 500)
        foreman["blast_furnace_coke"] = 30
        foreman["blast_furnace_temperature"] = 90
        worker.objectOption(GameObjects.find(Tile(1950, 4961), "blast_furnace_pump"), "Operate")
        tick(12)

        assertEquals(400, worker.levels.get(Skill.Constitution))
        assertFalse(worker.hasClock("blast_furnace_pumping"))
    }

    @Test
    fun `Overheating can't kill`() {
        val worker = worker(Skill.Strength, Tile(1951, 4961))
        worker.levels.set(Skill.Constitution, 5)
        foreman["blast_furnace_coke"] = 30
        foreman["blast_furnace_temperature"] = 98
        worker.objectOption(GameObjects.find(Tile(1950, 4961), "blast_furnace_pump"), "Operate")
        tick(8)

        assertEquals(1, worker.levels.get(Skill.Constitution))
        assertFalse(worker.hasClock("blast_furnace_pumping"))
    }

    @Test
    fun `Menus and levelling up don't give up the station`() {
        val worker = worker(Skill.Agility, Tile(1948, 4966))
        worker["skip_level_up"] = false
        worker.experience.set(Skill.Agility, Level.experience(Skill.Agility, 31) - 3)
        worker.objectOption(pedals, "Pedal")
        tickIf { worker.dialogue == null }
        assertEquals("dialogue_level_up", worker.dialogue)
        worker.open("blast_furnace_gauge")
        repeat(5) {
            tick()
            assertTrue(worker.hasClock("blast_furnace_pedalling"))
            assertNull(GameObjects.findOrNull(Tile(1947, 4966), "blast_furnace_pedals"))
        }
    }

    @Test
    fun `Teleporting home gives up the station`() {
        val worker = worker(Skill.Agility, Tile(1948, 4966))
        worker.objectOption(pedals, "Pedal")
        tick(4)
        assertTrue(worker.hasClock("blast_furnace_pedalling"))
        worker.interfaceOption("modern_spellbook", "lumbridge_home_teleport", "Cast")
        tickIf { worker.tile == Tile(1947, 4966) }
        tick()
        // The client loops the animation until it's sent an empty one
        assertTrue(worker.visuals.flagged(VisualMask.PLAYER_ANIMATION_MASK))
        assertEquals(-1, worker.visuals.animation.stand)
        tick(2)

        val xp = worker.experience.get(Skill.Agility)
        tick(3)
        assertEquals(xp, worker.experience.get(Skill.Agility))
        assertFalse(worker.hasClock("blast_furnace_pedalling"))
    }

    @Test
    fun `Coke is shovelled into the stove`() {
        val worker = worker(Skill.Firemaking, Tile(1950, 4963))
        worker.inventory.add("spade")
        worker.objectOption(GameObjects.find(Tile(1950, 4964), "blast_furnace_coke"), "Collect")
        tick(3)
        assertEquals(1, worker.inventory.count("spadeful_of_coke"))
        assertEquals(0, worker.inventory.count("spade"))

        worker.objectOption(GameObjects.find(Tile(1948, 4963), "blast_furnace_stove_low"), "Refuel")
        tickIf { worker.inventory.contains("spadeful_of_coke") }
        assertEquals(5.0, worker.experience.get(Skill.Firemaking) - Level.experience(Skill.Firemaking, 30), 0.1)

        worker.inventory.add("spadeful_of_coke")
        foreman["blast_furnace_coke"] = 32 // Still full if some burns during the test
        worker.objectOption(GameObjects.find(Tile(1948, 4963), "blast_furnace_stove_low"), "Refuel")
        tick(3)
        assertEquals(1, worker.inventory.count("spadeful_of_coke"))
    }

    @Test
    fun `Bars are cooled for everyone nearby and then taken`() {
        val player = smith(60, Tile(1940, 4964))
        val friend = createPlayer(Tile(1941, 4965), "friend")
        for (each in listOf(player, friend)) {
            each["blast_furnace_dispenser"] = "hot"
            each["blast_furnace_steel_bar"] = 3
        }
        player.inventory.add("bucket_of_water")
        player.itemOnObject(GameObjects.find(Tile(1940, 4963), "blast_furnace_dispenser"), 0)
        tick(3)

        assertEquals(1, player.inventory.count("bucket"))
        assertEquals("cooled", player["blast_furnace_dispenser", "empty"])
        assertEquals("cooled", friend["blast_furnace_dispenser", "empty"])

        player.objectOption(GameObjects.find(Tile(1940, 4963), "blast_furnace_dispenser"), "Take")
        tick(2)
        player.interfaceOption("blast_furnace_bar_stock", "steel_bar", "Take 1")
        assertEquals(1, player.inventory.count("steel_bar"))
        player.interfaceOption("blast_furnace_bar_stock", "steel_bar_all", "Take All")
        assertEquals(3, player.inventory.count("steel_bar"))
        assertEquals("empty", player["blast_furnace_dispenser", "empty"])
    }

    @Test
    fun `Hot bars can't be taken`() {
        val player = smith(60, Tile(1940, 4964))
        player.objectOption(GameObjects.find(Tile(1940, 4963), "blast_furnace_dispenser"), "Search")
        tick(2)
        player["blast_furnace_dispenser"] = "hot"
        player["blast_furnace_steel_bar"] = 3

        player.interfaceOption("blast_furnace_bar_stock", "steel_bar_all", "Take All")
        assertEquals(0, player.inventory.count("steel_bar"))
    }

    @ParameterizedTest
    @CsvSource("iron_ore,5,42", "coal,10,225", "silver_ore,5,187", "mithril_ore,1,81")
    fun `Ordan unnotes ore for a fee rounded down`(ore: String, amount: Int, price: Int) {
        val player = createPlayer(Tile(1936, 4964))
        val ordan = createNPC("ordan", Tile(1936, 4966))
        player.inventory.add("${ore}_noted", 12)
        player.inventory.add("coins", 1000)
        player.itemOnNpc(ordan, 0)
        tickIf { player.dialogue == null }
        player.dialogueOption(listOf(1, 5, 10).indexOf(amount) + 1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipIfOpen()

        assertEquals(amount, player.inventory.count(ore))
        assertEquals(12 - amount, player.inventory.count("${ore}_noted"))
        assertEquals(1000 - price, player.inventory.count("coins"))
    }

    @Test
    fun `Ordan only unnotes ore he sells`() {
        val player = createPlayer(Tile(1936, 4964))
        val ordan = createNPC("ordan", Tile(1936, 4966))
        player.inventory.add("runite_ore_noted", 12)
        player.inventory.add("coins", 1000)
        player.itemOnNpc(ordan, 0)
        tickIf { player.dialogue == null }
        player.skipDialogues()

        assertEquals(12, player.inventory.count("runite_ore_noted"))
        assertNull(player.dialogue)
    }

    @Test
    fun `Dwarven miners deliver ore to Ordan`() {
        createPlayer(Tile(1945, 4960))
        createNPC("ordan", Tile(1936, 4966))
        tickIf { NPCs.none { it.id.startsWith("dwarven_miner") } }
        val miner = NPCs.first { it.id.startsWith("dwarven_miner") }
        tickIf { miner.tile != Tile(1936, 4965) }
        tickIf { miner.tile != Tile(1940, 4958) }
        tick(6)
        assertTrue(NPCs.none { it === miner })
    }

    @Test
    fun `Anvils in the furnace need level 60`() {
        val player = smith(59, Tile(1938, 4970))
        player.inventory.add("bronze_bar")
        player.inventory.add("blast_fusion_hammer")
        val anvil = GameObjects.find(Tile(1938, 4971), "anvil_blast_furnace")
        player.itemOnObject(anvil, 0)
        tick(3)
        assertFalse(player.hasOpen("smithing"))

        player.levels.set(Skill.Smithing, 60)
        player.itemOnObject(anvil, 0)
        tick(3)
        assertTrue(player.hasOpen("smithing"))
    }

    @Test
    fun `Blast fusion hammer is sold back for what it cost`() {
        val player = createPlayer(Tile(1944, 4959))
        player["while_guthix_sleeps"] = "completed"
        player.inventory.add("coins", 1_000_000)
        player.npcOption(foreman, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipIfOpen()
        assertEquals(1, player.inventory.count("blast_fusion_hammer"))
        assertEquals(0, player.inventory.count("coins"))

        player.itemOnNpc(foreman, player.inventory.indexOf("blast_fusion_hammer"))
        tick(2)
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipIfOpen()
        assertEquals(0, player.inventory.count("blast_fusion_hammer"))
        assertEquals(1_000_000, player.inventory.count("coins"))
    }

    private val belt: GameObject
        get() = GameObjects.find(Tile(1943, 4967), "blast_furnace_conveyor_belt")

    private val pedals: GameObject
        get() = GameObjects.find(Tile(1947, 4966), "blast_furnace_pedals")

    private fun smith(level: Int, tile: Tile = Tile(1942, 4967)) = createPlayer(tile, "smith") {
        it.experience.set(Skill.Smithing, Level.experience(Skill.Smithing, level))
        it.levels.set(Skill.Smithing, level)
    }

    private fun worker(skill: Skill, tile: Tile, name: String = "worker") = createPlayer(tile, name) {
        it.experience.set(skill, Level.experience(skill, 30))
        it.levels.set(skill, 30)
    }

    private fun askToSmelt(player: Player) {
        player.npcOption(foreman, "Talk-to")
        tickIf { player.dialogue == null }
        player.skipDialogues()
        player.dialogueOption(1)
        player.skipDialogues()
        player.dialogueOption(3)
        player.skipDialogues()
    }

    private fun putOre(player: Player) {
        player.objectOption(belt, "Put-ore-on")
        tickIf { player.dialogue == null }
        player.dialogueOption(1)
        tick()
    }

    private fun smelt() {
        foreman["blast_furnace_temperature"] = 60
        tick(4)
    }

    private fun Player.skipIfOpen() {
        if (dialogue != null) {
            skipDialogues()
        }
    }
}

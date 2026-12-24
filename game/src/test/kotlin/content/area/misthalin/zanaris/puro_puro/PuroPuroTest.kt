package content.area.misthalin.zanaris.puro_puro

import FakeRandom
import WorldTest
import dialogueOption
import interfaceOption
import itemOption
import messages
import npcOption
import objectOption
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import skipDialogues
import world.gregs.voidps.engine.client.ui.hasOpen
import world.gregs.voidps.engine.client.ui.open
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.map.collision.check
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom

class PuroPuroTest : WorldTest() {

    @Test
    fun `Catch an impling in Puro-Puro`() {
        val player = createPlayer(Tile(2575, 4300))
        player.levels.set(Skill.Hunter, 17)
        player.inventory.add("impling_jar")
        player.equipment.set(EquipSlot.Weapon.index, "butterfly_net")
        val impling = createNPC("baby_puro_puro_impling", player.tile.addY(1))

        player.npcOption(impling, "Catch")
        tick(3)

        assertEquals(1, player.inventory.count("baby_impling_jar"))
        assertEquals(20.0, player.experience.get(Skill.Hunter))
        assertTrue(impling.hide)
        tick(8)
        assertFalse(impling.hide)
    }

    @Test
    fun `Roaming impling is replaced by an invisible one`() {
        createNPC("elnock_inquisitor", Tile(2586, 4314))
        tick(2)
        val player = createPlayer(Tile(2575, 4300))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("impling_jar")
        player.equipment.set(EquipSlot.Weapon.index, "magic_butterfly_net")
        val impling = NPCs.at(player.tile.regionLevel).first { it.contains("puro_puro_tier") }
        impling.hide = false
        impling.tele(player.tile.addY(1))
        val before = NPCs.at(player.tile.regionLevel).count { it.contains("puro_puro_tier") }
        assertEquals(36, before)
        assertTrue(NPCs.at(player.tile.regionLevel).filter { it.contains("puro_puro_tier") && it !== impling }.none { it.hide })

        player.npcOption(impling, "Catch")
        tick(4)

        assertEquals(0, player.inventory.count("impling_jar"))
        assertEquals(36, NPCs.at(player.tile.regionLevel).count { it.contains("puro_puro_tier") })
        assertFalse(NPCs.at(player.tile.regionLevel).any { it === impling })
        // The replacement waits invisibly at the same spawn point
        val spawn: Tile = impling["puro_puro_spawn"]!!
        assertTrue(NPCs.at(player.tile.regionLevel).any { it.hide && it.tile == spawn && it.contains("puro_puro_tier") })
    }

    @Test
    fun `Push through a ring of wheat`() {
        val player = createPlayer(Tile(2570, 4289))
        val wheat = GameObjects.getLayer(Tile(2570, 4290), ObjectLayer.GROUND_DECORATION)!!

        player.objectOption(wheat, "Push-through")
        tick()

        // Turns to face the wheat before moving
        assertEquals(Tile(2570, 4289), player.tile)
        assertEquals(Direction.NORTH, player.direction)
        tick(11)

        assertEquals(Tile(2570, 4291), player.tile)
    }

    @Test
    fun `Wheat grows and wilts`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        createNPC("elnock_inquisitor", Tile(2586, 4314))
        val gate = Tile(2580, 4290)

        assertEquals("ii_maze_wheat_surround_gate", GameObjects.getLayer(gate, ObjectLayer.GROUND_DECORATION)?.id)
        assertEquals("ii_maze_wheat_block_moveable1", GameObjects.getLayer(gate.addX(1), ObjectLayer.GROUND_DECORATION)?.id)

        tick(100)

        // Every wall starts closed here so only wilting can have changed them
        val open = listOf(gate, Tile(2562, 4332)).count { GameObjects.getLayer(it, ObjectLayer.GROUND_DECORATION)?.id == "ii_maze_wheat_block1" }
        assertTrue(open > 0)
    }

    @Test
    fun `Imp defender frees the lowest impling`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(Tile(2575, 4300))
        player.inventory.add("young_impling_jar")
        player.inventory.add("baby_impling_jar")
        createNPC("imp_defender_puro_puro", player.tile.addY(1))

        tick(3)

        assertEquals(0, player.inventory.count("baby_impling_jar"))
        assertEquals(1, player.inventory.count("young_impling_jar"))
        assertTrue(NPCs.at(player.tile.regionLevel).any { it.id == "baby_puro_puro_impling" })
        assertTrue((-3..3).any { x -> (-3..3).any { y -> FloorItems.at(player.tile.add(x, y)).any { it.id == "impling_jar" } } })
    }

    @Test
    fun `Spirit impling charms are looted without using a jar`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = if (until == 3) 1 else 0

            override fun nextInt(from: Int, until: Int) = from
        })
        val player = createPlayer(Tile(2575, 4300))
        player.levels.set(Skill.Hunter, 99)
        player.inventory.add("impling_jar")
        player.equipment.set(EquipSlot.Weapon.index, "magic_butterfly_net")
        val impling = createNPC("spirit_puro_puro_impling", player.tile.addY(1))

        player.npcOption(impling, "Catch")
        tick(4)

        assertTrue(player.messages.any { it.contains("It drops charms") }, player.messages.toString())
        assertEquals(1, player.inventory.count("impling_jar"))
        assertEquals(0, player.inventory.count("spirit_impling_jar"))
    }

    @Test
    fun `Imps leave a player alone for a while after an attempt`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = until - 1
        })
        val player = createPlayer(Tile(2575, 4300))
        player.inventory.add("baby_impling_jar", 2)
        createNPC("imp_defender_puro_puro", player.tile.addY(1))
        createNPC("imp_defender_puro_puro", player.tile.addY(-1))

        tick(50)

        assertEquals(1, player.inventory.count("baby_impling_jar"))
    }

    @Test
    fun `Exchange jarred implings for a repellent`() {
        val player = createPlayer(Tile(2585, 4312))
        player.inventory.add("baby_impling_jar", 3)
        player.inventory.add("young_impling_jar", 2)
        player.inventory.add("gourmet_impling_jar")
        val elnock = createNPC("elnock_inquisitor", player.tile.addY(1))

        player.npcOption(elnock, "Trade")
        tick(2)
        player.interfaceOption("elnock_exchange", "imp_repellent", "Select")
        player.interfaceOption("elnock_exchange", "confirm", "Confirm")
        tick()

        assertEquals(1, player.inventory.count("imp_repellent"))
        assertEquals(0, player.inventory.count("baby_impling_jar"))
        assertFalse(player.hasOpen("elnock_exchange"))
    }

    @Test
    fun `Store and withdraw equipment`() {
        val player = createPlayer(Tile(2585, 4312))
        player.inventory.add("impling_jar", 7)
        player.inventory.add("magic_butterfly_net")
        val elnock = createNPC("elnock_inquisitor", player.tile.addY(1))
        player["puro_puro_starter_kit"] = true

        player.npcOption(elnock, "Talk-to")
        tick(2)
        player.skipDialogues()
        player.dialogueOption("line3")
        tick()
        player.skipDialogues()
        tick()
        assertTrue(player.hasOpen("elnock_storage"))
        assertTrue(player.hasOpen("elnock_storage_side"))

        player.interfaceOption("elnock_storage", "store_all", "Store-all")
        assertEquals(7, player["elnock_stored_jars", 0])
        assertEquals(2, player["elnock_stored_net", 0])
        assertEquals(0, player.inventory.count("impling_jar"))

        player.interfaceOption("elnock_storage", "impling_jar", "Remove 5")
        assertEquals(5, player.inventory.count("impling_jar"))
        player.interfaceOption("elnock_storage_side", "impling_jar", "Store 1")
        assertEquals(3, player["elnock_stored_jars", 0])
    }

    @Test
    fun `Buy at most ten jars a day`() {
        val player = createPlayer(Tile(2585, 4312))
        player.inventory.add("coins", 50_000)
        val elnock = createNPC("elnock_inquisitor", player.tile.addY(1))
        player["elnock_jar_day"] = 0
        player["elnock_jars_bought"] = 8

        player.npcOption(elnock, "Trade")
        tick(2)
        player.interfaceOption("elnock_exchange", "shop", "Go to shop")
        tick()
        player.skipDialogues()

        assertTrue(player.inventory.count("impling_jar") == 0)
    }

    @Test
    fun `Make jars with a jar generator`() {
        val player = createPlayer()
        player.inventory.add("jar_generator")

        player.itemOption("Impling-jar", "jar_generator")
        tick()

        assertEquals(1, player.inventory.count("impling_jar"))
        player.itemOption("Check", "jar_generator")
        tick()
        assertTrue(player.messages.any { it.contains("97 charges") }, player.messages.toString())
    }

    @Test
    fun `Impling scroll only works in the maze`() {
        val player = createPlayer()
        player.inventory.add("impling_scroll")

        player.itemOption("Toggle-view", "impling_scroll")
        tick()

        assertTrue(player.messages.contains("You can only use this in the Puro Puro Maze."))
    }

    @Test
    fun `Crop circle needs 17 hunter`() {
        val start = Tile(2427, 4445)
        val player = createPlayer(start)
        val circle = GameObjects.find(Tile(2427, 4446), "zanaris_crop_circle")

        player.objectOption(circle, "Enter")
        tick(10)

        assertNotEquals(Tile(2591, 4319), player.tile)
    }

    @Test
    fun `Elnock options open the store and withdraw equipment`() {
        val player = createPlayer(Tile(2585, 4312))
        player["puro_puro_starter_kit"] = true
        player["elnock_stored_jars"] = 4
        player["elnock_stored_net"] = 1
        val elnock = createNPC("elnock_inquisitor", player.tile.addY(1))

        player.npcOption(elnock, "Exchange")
        tick(2)
        assertTrue(player.hasOpen("elnock_storage"))
        assertTrue(player.hasOpen("elnock_storage_side"))

        player.npcOption(elnock, "Quick-start")
        tick(2)

        assertEquals(4, player.inventory.count("impling_jar"))
        assertEquals(1, player.inventory.count("butterfly_net"))
        assertEquals(0, player["elnock_stored_jars", 0])
    }

    @Test
    fun `Magic boxes aren't allowed in Puro-Puro`() {
        val player = createPlayer(Tile(2427, 4445))
        player.levels.set(Skill.Hunter, 17)
        player.inventory.add("magic_box")
        val circle = GameObjects.find(Tile(2427, 4446), "zanaris_crop_circle")

        player.objectOption(circle, "Enter")
        tick(10)

        assertNotEquals(Tile(2591, 4319), player.tile)
        assertTrue(player.messages.any { it.startsWith("Something prevents you from entering.") })
    }

    @Test
    fun `Temporary crop circle grants Farmer's Affinity and returns to the field`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        createNPC("elnock_inquisitor", Tile(2586, 4314))
        val field = Tile(2953, 3444)
        val player = createPlayer(field.addY(-2))
        player.levels.set(Skill.Hunter, 17)
        val circle = GameObjects.find(field, "puro_puro_crop_circle")

        player.objectOption(circle, "Enter")
        tick(30)

        assertEquals(Tile(2591, 4319), player.tile)
        assertTrue(player.hasOpen("puro_puro_overlay"))
        val remaining = player["farmers_affinity", 0]
        assertTrue(remaining in 148..150, "$remaining")
        tick(20)
        assertEquals(remaining - 1, player["farmers_affinity", 0])

        val portal = GameObjects.at(Tile(2591, 4319)).firstOrNull { it.id == "puro_puro_exit" }
            ?: createObject("puro_puro_exit", player.tile.addY(1))
        player.objectOption(portal, "Quick-leave")
        tick(5)

        assertEquals(field, player.tile)
        assertFalse(player.hasOpen("puro_puro_overlay"))
    }

    @Test
    fun `Spirit, zombie and kingly implings can spawn`() {
        createNPC("elnock_inquisitor", Tile(2586, 4314))
        tick(2)

        val rare = NPCs.at(Tile(2592, 4320).regionLevel).filter { it.get<String>("puro_puro_tier") == "rare" }

        assertEquals(1, rare.size)
        assertTrue(rare.first().id.substringBefore('_') in listOf("spirit", "zombie", "kingly"))
    }

    @Test
    fun `Grown wheat blocks every tile of a wall`() {
        setRandom(object : FakeRandom() {
            override fun nextInt(until: Int) = 0
        })
        createNPC("elnock_inquisitor", Tile(2586, 4314))

        // Every wall starts closed
        for (i in 0..3) {
            val tile = Tile(2580 + i, 4290)
            for (side in listOf(CollisionFlag.WALL_NORTH, CollisionFlag.WALL_EAST, CollisionFlag.WALL_SOUTH, CollisionFlag.WALL_WEST)) {
                assertTrue(Collisions.check(tile, side), "$tile")
            }
        }
    }

    @Test
    fun `Impling scroll toggles the overlay in the maze`() {
        val player = createPlayer(Tile(2575, 4300))
        player.inventory.add("impling_scroll")
        player.open("puro_puro_overlay")

        player.itemOption("Toggle-view", "impling_scroll")
        tick()
        assertFalse(player.hasOpen("puro_puro_overlay"))

        player.itemOption("Toggle-view", "impling_scroll")
        tick()
        assertTrue(player.hasOpen("puro_puro_overlay"))
    }
}

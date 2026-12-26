package content.entity.npc

import FakeRandom
import WorldTest
import content.activity.event.random.InPlaceRandomEvent
import content.entity.combat.hit.directHit
import itemOption
import objectOption
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.client.instruction.handle.interactObject
import world.gregs.voidps.engine.entity.World
import world.gregs.voidps.engine.entity.character.mode.combat.CombatMovement
import world.gregs.voidps.engine.entity.character.mode.interact.Interact
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.skill.Skill
import world.gregs.voidps.engine.entity.item.floor.FloorItems
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.engine.queue.queue
import world.gregs.voidps.type.Tile
import world.gregs.voidps.type.setRandom
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NPCSpawnTimingTest : WorldTest() {

    @Test
    fun `Added npc is found at once and first processed on the next tick`() {
        val player = createPlayer(emptyTile)
        player["random_event"] = "test"
        val tile = emptyTile.addY(2)
        var queued = false

        val npc = NPCs.add("chicken", tile, ticks = 5, owner = player)
        npc["random_event"] = "test"
        npc["random_event_life"] = 100
        npc.softTimers.start(InPlaceRandomEvent.NAG_TIMER)
        npc.queue("spawn_timing") { queued = true }

        assertEquals(listOf(npc), NPCs.at(tile))
        assertEquals(npc, NPCs.indexed(npc.index))
        assertFalse(queued)
        assertEquals(100, npc["random_event_life", 0])
        assertEquals(-6, npc.lifecycle)

        tick()

        assertTrue(queued)
        assertEquals(99, npc["random_event_life", 0])
        assertEquals(-5, npc.lifecycle)
    }

    @Test
    fun `Npc added from a world queue isn't processed until the following tick`() {
        var added: NPC? = null
        var queued = false
        World.queue("spawn_timing") {
            val npc = NPCs.add("chicken", emptyTile, ticks = 5)
            npc.queue("spawn_timing") { queued = true }
            added = npc
        }

        tick()

        val npc = assertNotNull(added)
        assertEquals(listOf(npc), NPCs.at(emptyTile))
        assertFalse(queued)
        assertEquals(-6, npc.lifecycle)

        tick()

        assertTrue(queued)
        assertEquals(-5, npc.lifecycle)
    }

    @Test
    fun `Added npc is processed once before it starts hunting`() {
        createPlayer(emptyTile)
        val npc = NPCs.add("highwayman_no_hood", emptyTile.addY(2))

        tick()
        assertFalse(npc.mode is CombatMovement || npc.mode is Interact)

        tick()
        assertTrue(npc.mode is CombatMovement || npc.mode is Interact)
    }

    @Test
    fun `Removed npc is gone at once and keeps its index until the next tick`() {
        allocate(emptyTile)
        val empty = collisions(emptyTile)
        val npc = createNPC("chicken", emptyTile)
        val index = npc.index
        assertNotEquals(empty, collisions(emptyTile))

        NPCs.remove(npc)

        assertNull(NPCs.findOrNull(emptyTile, "chicken"))
        assertNull(NPCs.indexed(index))
        assertEquals(empty, collisions(emptyTile)) // npcDespawn has already run
        assertEquals(index, npc.index)

        tick()

        assertEquals(-1, npc.index)
    }

    @Test
    fun `Removing then adding on the same tick leaves a single npc`() {
        allocate(emptyTile)
        val first = createNPC("chicken", emptyTile)
        tick()
        val index = first.index

        NPCs.remove(first)
        val second = NPCs.add("chicken", emptyTile)

        assertEquals(listOf(second), NPCs.at(emptyTile))
        assertNotEquals(index, second.index)

        tick()

        assertEquals(listOf(second), NPCs.at(emptyTile))
    }

    @Test
    fun `Removing a walking npc leaves no collision behind`() {
        allocate(emptyTile)
        val before = collisions(emptyTile)
        val npc = createNPC("chicken", emptyTile)
        tick()
        npc.walkTo(emptyTile.addX(5))
        tick(2)
        assertNotEquals(emptyTile, npc.tile)

        NPCs.remove(npc)

        assertEquals(before, collisions(emptyTile))
        tick(2)
        assertEquals(before, collisions(emptyTile))
    }

    @Test
    fun `Box trap and its npc collapse on the same tick`() {
        val player = createPlayer()
        val start = player.tile
        player.inventory.add("box_trap")
        player.levels.set(Skill.Hunter, 99)

        player.itemOption("Lay", "box_trap")
        tick(3)
        assertTrue(GameObjects.at(start).any { it.id == "box_trap" })
        assertNotNull(NPCs.findOrNull(start, "hunting_box_trap_npc"))

        var limit = 120
        while (NPCs.findOrNull(start, "hunting_box_trap_npc") != null) {
            assertTrue(GameObjects.at(start).any { it.id == "box_trap" })
            assertTrue(limit-- > 0, "Trap never collapsed")
            tick()
        }

        assertFalse(GameObjects.at(start).any { it.id == "box_trap" })
        assertEquals(0, player["trap_count", 0])
        assertEquals(1, FloorItems.at(start).count { it.id == "box_trap" })
    }

    @Test
    fun `Dismantling a box trap removes it without also collapsing it`() {
        val player = createPlayer()
        val start = player.tile
        player.inventory.add("box_trap")
        player.levels.set(Skill.Hunter, 99)

        player.itemOption("Lay", "box_trap")
        tick(3)
        val trap = assertNotNull(GameObjects.at(start).firstOrNull { it.id == "box_trap" })

        player.objectOption(trap, "Dismantle")
        tick(5)

        assertFalse(GameObjects.at(start).any { it.id == "box_trap" })
        assertNull(NPCs.findOrNull(start, "hunting_box_trap_npc"))
        assertEquals(1, player.inventory.count("box_trap"))
        assertEquals(0, player["trap_count", 0])
        assertTrue(FloorItems.at(start).none { it.id == "box_trap" })
    }

    @Test
    fun `Killing the last npc of a fight cave wave starts the next wave once`() {
        setRandom(object : FakeRandom() {
            override fun nextBits(bitCount: Int): Int = 0
        })
        val player = createPlayer(Tile(2438, 5168), "JalYt-spawn")
        player["god_mode"] = true
        val entrance = GameObjects.find(Tile(2437, 5166), "cave_entrance_fight_cave")
        player.interactObject(entrance, "Enter")
        tick(5)
        assertEquals(1, player["fight_cave_wave", 0])
        val npc = NPCs.at(player.tile.regionLevel).single()

        npc.directHit(player, npc.levels.get(Skill.Constitution))
        tick(10)

        assertEquals(2, player["fight_cave_wave", 0])
        assertEquals(2, player["fight_cave_remaining", 0])
        assertEquals(listOf("tz_kih", "tz_kih_spawn_point"), NPCs.at(player.tile.regionLevel).map { it.id }.sorted())
    }

    private fun allocate(tile: Tile) {
        for (x in -8..16 step 8) {
            for (y in -8..8 step 8) {
                Collisions.allocateIfAbsent(tile.x + x, tile.y + y, tile.level)
            }
        }
    }

    private fun collisions(tile: Tile): List<Int> = (-2..8).flatMap { x ->
        (-2..2).map { y -> Collisions[tile.x + x, tile.y + y, tile.level] }
    }
}

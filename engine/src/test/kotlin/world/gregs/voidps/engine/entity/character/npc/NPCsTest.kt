package world.gregs.voidps.engine.entity.character.npc

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.MAX_NPCS
import world.gregs.voidps.engine.entity.Spawn
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.script
import world.gregs.voidps.type.Direction
import world.gregs.voidps.type.Tile

class NPCsTest {

    @BeforeEach
    fun setup() {
        val definitions = NPCDefinitions.init(arrayOf(NPCDefinition(0)))
        definitions.ids = mapOf("test" to 0)
        NPCs.clear()
    }

    @AfterEach
    fun teardown() {
        Spawn.close()
        Despawn.close()
        NPCs.clear()
    }

    @Test
    fun `Add character to list`() {
        val npc = NPCs.add("test", Tile(1))
        assertEquals("test", npc.id)
        assertEquals(Tile(1), npc.tile)
        assertEquals(1, npc.index)
        assertEquals(npc, NPCs.indexed(1))
        assertEquals(listOf(npc), NPCs.at(Tile(1)))
        assertEquals(listOf(npc), NPCs.at(Tile(1).regionLevel))
        assertEquals(npc, NPCs.findBySpawnOrNull(Tile(1), "test"))
        assertEquals(1, NPCs.size)
    }

    @Test
    fun `Invalid NPCs aren't added`() {
        val npc = NPCs.add("invalid", Tile(1))
        assertEquals("invalid", npc.id)
        assertEquals(Tile(1), npc.tile)
        assertEquals(-1, npc.index)
        assertNull(NPCs.indexed(1))
        assertEquals(0, NPCs.size)
        assertFalse(NPCs.remove(npc))
    }

    @Test
    fun `Spawn handlers can see direction, owner and despawn ticks`() {
        var called = 0
        script {
            npcSpawn {
                called++
                assertEquals(this, NPCs.indexed(index))
                assertEquals(Direction.EAST, direction)
                assertEquals("name", get<String>("owner"))
                assertEquals(-11, lifecycle)
            }
        }
        NPCs.add("test", Tile(1), Direction.EAST, ticks = 10, owner = Player(accountName = "name"))
        assertEquals(1, called)
    }

    @Test
    fun `Remove character from list`() {
        val npc = NPCs.add("test", Tile(1))

        assertTrue(NPCs.remove(npc))

        assertNull(NPCs.indexed(1))
        assertTrue(NPCs.at(Tile(1)).isEmpty())
        assertTrue(NPCs.at(Tile(1).regionLevel).isEmpty())
        assertNull(NPCs.findBySpawnOrNull(Tile(1), "test"))
        assertEquals(0, NPCs.size)
    }

    @Test
    fun `Removed character can't be removed again`() {
        var despawns = 0
        script {
            npcDespawn {
                despawns++
                assertFalse(NPCs.remove(this))
            }
        }
        val npc = NPCs.add("test", Tile(1))
        assertTrue(NPCs.remove(npc))
        assertFalse(NPCs.remove(npc))
        NPCs.run()
        assertFalse(NPCs.remove(npc))
        assertEquals(1, despawns)
        assertEquals(0, NPCs.size)
    }

    @Test
    fun `Removed character keeps its index until the next tick`() {
        val npc = NPCs.add("test", Tile(1))
        NPCs.remove(npc)
        assertEquals(1, npc.index)
        assertEquals(2, NPCs.add("test", Tile(1)).index)

        NPCs.run()

        assertEquals(-1, npc.index)
    }

    @Test
    fun `Indices are only reused once released`() {
        val npcs = (1 until MAX_NPCS).map { NPCs.add("test", Tile(1)) }
        assertEquals(-1, NPCs.add("test", Tile(1)).index)

        NPCs.remove(npcs[4])
        NPCs.remove(npcs[9])
        assertEquals(-1, NPCs.add("test", Tile(1)).index)

        NPCs.run()
        assertEquals(5, NPCs.add("test", Tile(1)).index)
        assertEquals(10, NPCs.add("test", Tile(1)).index)
        assertEquals(-1, NPCs.add("test", Tile(1)).index)
        assertEquals(MAX_NPCS - 1, NPCs.size)
    }

    @Test
    fun `Iterate over removed index`() {
        val npc1 = NPCs.add("test", Tile(1))
        val npc2 = NPCs.add("test", Tile(1))
        val npc3 = NPCs.add("test", Tile(1))

        assertTrue(NPCs.remove(npc2))

        val iterator = NPCs.iterator()
        assertTrue(iterator.hasNext())
        assertEquals(npc1, iterator.next())
        assertEquals(npc3, iterator.next())
        assertFalse(iterator.hasNext())
    }

    @Test
    fun `Remove next character while iterating`() {
        val npc1 = NPCs.add("test", Tile(1))
        val npc2 = NPCs.add("test", Tile(1))
        val npc3 = NPCs.add("test", Tile(1))

        val visited = mutableListOf<NPC>()
        for (npc in NPCs) {
            visited.add(npc)
            NPCs.remove(npc2)
        }

        assertEquals(listOf(npc1, npc3), visited)
    }

    @Test
    fun `Clear region when despawning removes others`() {
        val npcs = (0 until 4).map { NPCs.add("test", Tile(it)) }
        val other = NPCs.add("test", Tile(500, 500))
        script {
            npcDespawn {
                NPCs.remove(npcs[1])
                NPCs.remove(npcs[2])
            }
        }
        NPCs.clear(Tile(1).regionLevel)

        assertEquals(listOf(other), NPCs.toList())
        assertEquals(1, NPCs.size)
    }

    @Test
    fun `Clear all characters in list`() {
        NPCs.add("test", Tile(1))
        NPCs.clear()

        assertNull(NPCs.indexed(1))
        assertEquals(0, NPCs.size)
        assertEquals(1, NPCs.add("test", Tile(1)).index)
    }
}

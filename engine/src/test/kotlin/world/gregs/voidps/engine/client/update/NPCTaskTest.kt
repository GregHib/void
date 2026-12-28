package world.gregs.voidps.engine.client.update

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import world.gregs.voidps.cache.definition.data.NPCDefinition
import world.gregs.voidps.engine.GameLoop
import world.gregs.voidps.engine.client.update.iterator.SequentialIterator
import world.gregs.voidps.engine.data.definition.NPCDefinitions
import world.gregs.voidps.engine.entity.Despawn
import world.gregs.voidps.engine.entity.character.mode.Mode
import world.gregs.voidps.engine.entity.character.npc.NPC
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.script
import world.gregs.voidps.type.Tile

class NPCTaskTest {

    private val task = NPCTask(SequentialIterator())

    private class CountMode(private val block: () -> Unit = {}) : Mode {
        var ticks = 0

        override fun tick() {
            ticks++
            block()
        }
    }

    @BeforeEach
    fun setup() {
        val definitions = NPCDefinitions.init(arrayOf(NPCDefinition(0)))
        definitions.ids = mapOf("test" to 0)
        NPCs.clear()
    }

    @AfterEach
    fun teardown() {
        Despawn.close()
        NPCs.clear()
    }

    private fun tick() {
        GameLoop.tick++
        NPCs.run()
        task.run()
    }

    private fun add(mode: Mode, ticks: Int = -1): NPC {
        val npc = NPCs.add("test", Tile(1), ticks = ticks)
        npc.mode = mode
        return npc
    }

    @Test
    fun `Added npc is first processed the next tick`() {
        val mode = CountMode()
        add(mode)

        task.run()
        assertEquals(0, mode.ticks)

        tick()
        assertEquals(1, mode.ticks)
    }

    @Test
    fun `Npc added by another npc is first processed the next tick`() {
        val added = CountMode()
        var spawned: NPC? = null
        add(
            CountMode {
                if (spawned == null) {
                    spawned = add(added)
                }
            },
        )
        tick()
        assertEquals(spawned, NPCs.indexed(2))
        assertEquals(0, added.ticks)

        tick()
        assertEquals(1, added.ticks)
    }

    @Test
    fun `Npc removed by another npc isn't processed`() {
        val removed = CountMode()
        lateinit var target: NPC
        add(CountMode { NPCs.remove(target) })
        target = add(removed)

        tick()

        assertEquals(0, removed.ticks)
    }

    @Test
    fun `Npc isn't processed after it despawns`() {
        var despawns = 0
        script {
            npcDespawn {
                despawns++
            }
        }
        val mode = CountMode()
        add(mode, ticks = 2)

        tick()
        tick()
        assertEquals(2, mode.ticks)
        assertEquals(0, despawns)

        tick()
        assertEquals(2, mode.ticks)
        assertEquals(1, despawns)
        assertTrue(NPCs.none())
    }
}

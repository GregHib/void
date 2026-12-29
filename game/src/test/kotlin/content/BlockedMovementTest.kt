package content

import WorldTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.flag.CollisionFlag
import world.gregs.voidps.engine.client.instruction.InstructionHandlers
import world.gregs.voidps.engine.client.instruction.handle.interactPlayer
import world.gregs.voidps.engine.entity.character.mode.EmptyMode
import world.gregs.voidps.engine.entity.character.mode.Follow
import world.gregs.voidps.engine.entity.character.mode.Patrol
import world.gregs.voidps.engine.entity.character.mode.Retreat
import world.gregs.voidps.engine.entity.character.mode.interact.NPCOnPlayerInteract
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.engine.map.collision.Collisions
import world.gregs.voidps.network.client.instruction.InteractFloorItem
import world.gregs.voidps.type.Tile

/**
 * Collision is only allocated for tiles 0..23 so everything here stays inside that square
 */
class BlockedMovementTest : WorldTest() {

    private fun wall(add: Boolean) {
        for (y in 0..23) {
            if (add) {
                Collisions.add(8, y, 0, CollisionFlag.FLOOR)
            } else {
                Collisions.remove(8, y, 0, CollisionFlag.FLOOR)
            }
        }
    }

    @AfterEach
    fun clearWall() = wall(add = false)

    @Test
    fun `Blocked npc walk is given up`() {
        val npc = createNPC("man", Tile(4, 4))
        wall(add = true)
        npc.walkTo(Tile(20, 4))

        tick(20)

        assertEquals(EmptyMode, npc.mode)
        assertEquals(0, npc.steps.size)
    }

    @Test
    fun `Npc walk carries on if the way clears in time`() {
        val npc = createNPC("man", Tile(4, 6))
        wall(add = true)
        npc.walkTo(Tile(12, 6))
        tick(8)
        assertTrue(npc.steps.blocked)

        wall(add = false)
        tick(10)

        assertEquals(Tile(12, 6), npc.tile)
    }

    @Test
    fun `Blocked npc interaction is kept`() {
        // Out of attack range, so the npc has to walk closer
        val player = createPlayer(Tile(22, 10))
        val npc = createNPC("man", Tile(4, 10))
        wall(add = true)
        npc.interactPlayer(player, "Attack")

        tick(30)

        assertTrue(npc.mode is NPCOnPlayerInteract)
        assertTrue(npc.steps.blockedTicks > 20)
    }

    @Test
    fun `Blocked follow keeps counting and a new walk starts afresh`() {
        val player = createPlayer(Tile(16, 8))
        val npc = createNPC("man", Tile(4, 8))
        wall(add = true)
        npc.mode = Follow(npc, player)

        tick(30)

        assertTrue(npc.mode is Follow)
        assertTrue(npc.steps.blockedTicks > 20)

        npc.walkTo(Tile(2, 8))
        tick(5)

        assertEquals(Tile(2, 8), npc.tile)
    }

    @Test
    fun `Blocked patrol teleports to its next waypoint`() {
        val npc = createNPC("man", Tile(4, 14))
        wall(add = true)
        npc.mode = Patrol(npc, listOf(Tile(12, 14) to 0), loop = false)

        tick(25)
        assertEquals(Tile(7, 14), npc.tile)
        tick(15)

        assertEquals(Tile(12, 14), npc.tile)
        assertEquals(EmptyMode, npc.mode)
    }

    @Test
    fun `Patrol pauses at a waypoint before moving on`() {
        val npc = createNPC("man", Tile(4, 16))
        npc.mode = Patrol(npc, listOf(Tile(4, 16) to 5, Tile(6, 16) to 0), loop = false)

        tick(4)
        assertEquals(Tile(4, 16), npc.tile)
        tick(10)

        assertEquals(Tile(6, 16), npc.tile)
    }

    /**
     * The only tiles a npc at 7, 18 can flee to from a player directly west of it
     */
    private fun corner(add: Boolean) {
        for (tile in listOf(Tile(8, 17), Tile(8, 18), Tile(7, 17))) {
            if (add) {
                Collisions.add(tile.x, tile.y, 0, CollisionFlag.FLOOR)
            } else {
                Collisions.remove(tile.x, tile.y, 0, CollisionFlag.FLOOR)
            }
        }
    }

    @Test
    fun `Blocked retreat is given up`() {
        val player = createPlayer(Tile(5, 18))
        val npc = createNPC("man", Tile(7, 18))
        corner(add = true)
        npc.mode = Retreat(npc, player)

        tick(4)
        assertTrue(npc.mode is Retreat)
        tick(2)

        assertEquals(EmptyMode, npc.mode)
        corner(add = false)
    }

    @Test
    fun `Retreat only gives up when blocked for consecutive ticks`() {
        val player = createPlayer(Tile(5, 18))
        val npc = createNPC("man", Tile(7, 18))
        corner(add = true)
        npc.mode = Retreat(npc, player)
        tick(4)

        corner(add = false)
        tick(1)
        assertEquals(Tile(8, 17), npc.tile)
        Collisions.add(9, 16, 0, CollisionFlag.FLOOR)
        Collisions.add(9, 17, 0, CollisionFlag.FLOOR)
        Collisions.add(8, 16, 0, CollisionFlag.FLOOR)
        tick(4)

        assertTrue(npc.mode is Retreat)
        Collisions.remove(9, 16, 0, CollisionFlag.FLOOR)
        Collisions.remove(9, 17, 0, CollisionFlag.FLOOR)
        Collisions.remove(8, 16, 0, CollisionFlag.FLOOR)
    }

    @Test
    fun `Retreat carries on when cornered at max range`() {
        val player = createPlayer(Tile(9, 9))
        val npc = createNPC("man", Tile(4, 4))
        npc.tele(Tile(11, 11))
        npc.mode = Retreat(npc, player)

        tick(20)

        assertTrue(npc.mode is Retreat)
        assertEquals(Tile(11, 11), npc.tile)
    }

    @Test
    fun `Floor item is taken from beside a tile which becomes blocked`() {
        val player = createPlayer(Tile(4, 12))
        val item = createFloorItem("coins", Tile(16, 12))
        get<InstructionHandlers>().handle(player, InteractFloorItem(item.def.id, 16, 12, 2))
        tick(2)
        Collisions.add(16, 12, 0, CollisionFlag.FLOOR)

        tick(20)

        assertEquals(Tile(15, 12), player.tile)
        assertEquals(1, player.inventory.count("coins"))
        Collisions.remove(16, 12, 0, CollisionFlag.FLOOR)
    }
}

package content.minigame.castle_wars

import WorldTest
import itemOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.rsmod.game.pathfinder.LineValidator
import walk
import world.gregs.voidps.engine.data.definition.AnimationDefinitions
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.mode.move.hasLineOfSight
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
import world.gregs.voidps.engine.entity.obj.GameObjects
import world.gregs.voidps.engine.entity.obj.ObjectLayer
import world.gregs.voidps.engine.entity.obj.replace
import world.gregs.voidps.engine.get
import world.gregs.voidps.engine.inv.add
import world.gregs.voidps.engine.inv.equipment
import world.gregs.voidps.engine.inv.inventory
import world.gregs.voidps.network.login.protocol.visual.update.player.EquipSlot
import world.gregs.voidps.type.Tile

internal class CastleWarsBarricadeTest : WorldTest() {

    private val tile = Tile(2400, 3100)

    private fun player(): Player {
        // Spawning inside the arena without a team sends players back to the lobby, so walk in once equipped
        val player = createPlayer(Areas["castle_wars_teleport"].random())
        player.equipment.set(EquipSlot.Cape.index, "saradomin_cloak_castle_wars")
        player.tele(tile)
        player.inventory.add("barricade_castle_wars")
        return player
    }

    @Test
    fun `Barricades can't be set up on stepping stones or rocks`() {
        for (blocked in listOf(Tile(2378, 3085), Tile(2391, 9501), Tile(2391, 9502), Tile(2392, 9501), Tile(2392, 9502))) {
            assertNoBarricade(blocked)
        }
    }

    @Test
    fun `Barricades can't be set up on mined rocks`() {
        GameObjects.getLayer(Tile(2391, 9501), ObjectLayer.GROUND)!!.replace("castle_wars_blocked_tunnel_3")
        for (blocked in listOf(Tile(2391, 9501), Tile(2391, 9502), Tile(2392, 9501), Tile(2392, 9502))) {
            assertNoBarricade(blocked)
        }
    }

    private fun assertNoBarricade(blocked: Tile) {
        val player = player()
        player.tele(blocked)
        tick()

        player.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(0, NPCs.count { it.id.startsWith("castle_wars_barricade_") }, "$blocked")
        assertEquals(1, player.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Barricades can't be stacked in the same tick`() {
        val first = player()
        val second = player()

        first.itemOption("Set-up", "barricade_castle_wars")
        second.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(1, NPCs.count { it.id.startsWith("castle_wars_barricade_") })
        assertEquals(1, second.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Barricades can't be stacked on later ticks`() {
        val first = player()
        val second = player()

        first.itemOption("Set-up", "barricade_castle_wars")
        tick(5)
        second.tele(tile)
        tick()
        second.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(1, NPCs.count { it.id.startsWith("castle_wars_barricade_") })
    }

    @Test
    fun `Setting up a barricade doesn't move the player and plays an animation`() {
        val player = player()

        player.itemOption("Set-up", "barricade_castle_wars")
        // Item options run immediately and visuals are reset at the end of each tick
        assertEquals(AnimationDefinitions.get("human_pickupfloor").id, player.visuals.animation.force)
        tickIf(limit = 10) { NPCs.at(tile).none { it.id == "castle_wars_barricade_saradomin" } }

        assertEquals(tile, player.tile)
        assertEquals(0, player.delay)
        assertEquals(1, NPCs.at(tile).count { it.id == "castle_wars_barricade_saradomin" })
    }

    @Test
    fun `Teams can only set up 20 barricades`() {
        repeat(20) { createNPC("castle_wars_barricade_saradomin", tile.add(it + 2, 0)) }
        val player = player()

        player.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(20, NPCs.count { it.id == "castle_wars_barricade_saradomin" })
        assertEquals(1, player.inventory.count("barricade_castle_wars"))
    }

    @Test
    fun `Players can't walk through or path around barricades`() {
        val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3200, 3260))
        val player = createPlayer(Tile(3200, 3262))
        tick()

        player.walk(Tile(3200, 3258))
        tick(8)

        // The route ignores the barricade so the player walks straight up to it and stops
        assertEquals(Tile(3200, 3261), player.tile)
        assertTrue(barricade.tile.y == 3260)
    }

    @Test
    fun `Attacks can't pass over barricades`() {
        val player = createPlayer(Tile(3200, 3261))
        val target = createNPC("rat", Tile(3200, 3259))
        val barricade = createNPC("castle_wars_barricade_saradomin", Tile(3200, 3260))
        tick()
        val validator = get<LineValidator>()

        assertFalse(validator.hasLineOfSight(player, target))
        assertTrue(validator.hasLineOfSight(player, barricade))

        NPCs.remove(barricade)
        tick()

        assertTrue(validator.hasLineOfSight(player, target))
    }
}

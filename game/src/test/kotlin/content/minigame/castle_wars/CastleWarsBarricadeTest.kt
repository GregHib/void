package content.minigame.castle_wars

import WorldTest
import itemOption
import walk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import world.gregs.voidps.engine.data.definition.Areas
import world.gregs.voidps.engine.entity.character.move.tele
import world.gregs.voidps.engine.entity.character.npc.NPCs
import world.gregs.voidps.engine.entity.character.player.Player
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
        player.equipment.set(EquipSlot.Cape.index, "saradomin_team_cape")
        player.tele(tile)
        player.inventory.add("barricade_castle_wars")
        return player
    }

    @Test
    fun `Barricades can't be stacked in the same tick`() {
        val first = player()
        val second = player()

        first.itemOption("Set-up", "barricade_castle_wars")
        second.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(1, NPCs.filter { it.id.startsWith("castle_wars_barricade_") }.count())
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

        assertEquals(1, NPCs.filter { it.id.startsWith("castle_wars_barricade_") }.count())
    }

    @Test
    fun `Teams can only set up 10 barricades`() {
        repeat(10) { createNPC("castle_wars_barricade_saradomin", tile.add(it + 2, 0)) }
        val player = player()

        player.itemOption("Set-up", "barricade_castle_wars")
        tick(5)

        assertEquals(10, NPCs.filter { it.id == "castle_wars_barricade_saradomin" }.count())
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
}
